package com.khmercardarena.khmercardarena.game;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

import com.khmercardarena.khmercardarena.game.BaccaratEngine.RoundResult;
import com.khmercardarena.khmercardarena.game.GameDtos.CardView;
import com.khmercardarena.khmercardarena.game.GameDtos.GameState;
import com.khmercardarena.khmercardarena.game.GameDtos.HistoryEntry;
import com.khmercardarena.khmercardarena.game.GameDtos.RoundView;
import com.khmercardarena.khmercardarena.game.GameDtos.SeatView;

/**
 * In-memory state of a baccarat table (one per room). Pure game logic, no I/O.
 * All public methods are synchronized so the timer thread and request threads are safe.
 */
public class GameTable implements RoomGame {

    public static final long MIN_BET = 10;
    public static final long MAX_BET = 5000;
    public static final long BOT_START_CHIPS = 5000;
    public static final int MAX_HISTORY = 60;

    public enum Phase {
        BETTING, RESULT, ENDED
    }

    /** A player sitting at the table (human or bot). */
    public static class Seat {
        final Long userId; // null for bots
        final String username;
        final String displayName;
        final boolean bot;
        long chips;
        final Map<BetType, Long> bets = new EnumMap<>(BetType.class);
        long lastNet;

        Seat(Long userId, String username, String displayName, boolean bot, long chips) {
            this.userId = userId;
            this.username = username;
            this.displayName = displayName;
            this.bot = bot;
            this.chips = chips;
        }

        long totalBet() {
            return bets.values().stream().mapToLong(Long::longValue).sum();
        }

        public Long userId() {
            return userId;
        }
    }

    public record HumanInfo(Long userId, String username, String displayName, long chips) {
    }

    /** Result of a settled round for one human seat. */
    public record SeatResult(Long userId, long net, boolean hadBet) {
    }

    private static final String[] BOT_NAMES = {
            "Bot Sokha", "Bot Dara", "Bot Vireak", "Bot Srey Pov", "Bot Rithy", "Bot Chenda"
    };

    private final Long roomId;
    private final Shoe shoe;
    private final Random random;
    private final boolean fillBots;
    private final List<Seat> seats = new ArrayList<>();
    private final List<Seat> botPool = new ArrayList<>();
    private final LinkedList<HistoryEntry> history = new LinkedList<>();
    private final Set<Long> readyHumans = new HashSet<>();

    private Phase phase = Phase.BETTING;
    private int roundNumber = 0;
    private long phaseEndsAt;
    private long resultMillis;
    private RoundResult lastRound;
    private int idleRounds = 0;
    private String message = "";

    public GameTable(Long roomId, boolean fillBots, Shoe shoe, Random random) {
        this.roomId = roomId;
        this.fillBots = fillBots;
        this.shoe = shoe;
        this.random = random;
        for (int i = 0; i < BOT_NAMES.length; i++) {
            botPool.add(new Seat(null, "bot" + (i + 1), BOT_NAMES[i], true, BOT_START_CHIPS));
        }
    }

    public GameTable(Long roomId, boolean fillBots) {
        this(roomId, fillBots, new Shoe(), new Random());
    }

    // ---------------------------------------------------------------- seats

    /** Reconciles seats with the current set of human players in the room. */
    public synchronized void syncSeats(List<HumanInfo> humans, int maxPlayers) {
        seats.removeIf(s -> !s.bot && humans.stream().noneMatch(h -> Objects.equals(h.userId(), s.userId)));
        readyHumans.removeIf(id -> humans.stream().noneMatch(h -> Objects.equals(h.userId(), id)));

        for (HumanInfo human : humans) {
            Seat existing = findHuman(human.userId());
            if (existing == null) {
                seats.add(new Seat(human.userId(), human.username(), human.displayName(), false, human.chips()));
            } else {
                existing.chips = human.chips();
            }
        }

        seats.removeIf(s -> s.bot);
        if (fillBots) {
            int free = Math.max(0, maxPlayers - humans.size());
            for (int i = 0; i < free && i < botPool.size(); i++) {
                seats.add(botPool.get(i));
            }
        }
    }

    public synchronized void removeHuman(Long userId) {
        seats.removeIf(s -> !s.bot && Objects.equals(s.userId, userId));
        readyHumans.remove(userId);
    }

    public synchronized int humanCount() {
        return (int) seats.stream().filter(s -> !s.bot).count();
    }

    private Seat findHuman(Long userId) {
        return seats.stream()
                .filter(s -> !s.bot && Objects.equals(s.userId, userId))
                .findFirst()
                .orElse(null);
    }

    // ---------------------------------------------------------------- betting

    /** Starts a new betting phase. */
    public synchronized void beginBetting(long now, long durationMillis) {
        if (shoe.needsShuffle()) {
            shoe.shuffle();
        }
        roundNumber++;
        phase = Phase.BETTING;
        phaseEndsAt = now + durationMillis;
        lastRound = null;
        readyHumans.clear();
        message = "Place your bets";

        for (Seat seat : seats) {
            seat.bets.clear();
            seat.lastNet = 0;
        }
        seats.stream().filter(s -> s.bot).forEach(this::botBet);
    }

    private void botBet(Seat bot) {
        if (bot.chips < MIN_BET) {
            bot.chips = BOT_START_CHIPS; // bankruptcy relief
        }
        if (random.nextInt(100) >= 75) {
            return; // sits this round out
        }
        int roll = random.nextInt(100);
        BetType type = roll < 45 ? BetType.PLAYER : roll < 90 ? BetType.BANKER : BetType.TIE;
        long[] stakes = { 10, 50, 100, 200, 500 };
        long amount = stakes[random.nextInt(stakes.length)];
        if (amount > bot.chips) {
            amount = MIN_BET;
        }
        bot.bets.put(type, amount);
    }

    public synchronized void placeBet(Long userId, BetType type, long amount) {
        if (phase != Phase.BETTING) {
            throw new IllegalStateException("Betting is closed");
        }
        Seat seat = findHuman(userId);
        if (seat == null) {
            throw new IllegalStateException("You are not seated at this table");
        }
        if (amount < MIN_BET) {
            throw new IllegalArgumentException("Minimum bet is " + MIN_BET);
        }
        if (amount > MAX_BET) {
            throw new IllegalArgumentException("Maximum bet per spot is " + MAX_BET);
        }
        if ((type == BetType.PLAYER && seat.bets.containsKey(BetType.BANKER))
                || (type == BetType.BANKER && seat.bets.containsKey(BetType.PLAYER))) {
            throw new IllegalArgumentException("You cannot bet on both Player and Banker");
        }
        long newOnType = seat.bets.getOrDefault(type, 0L) + amount;
        if (newOnType > MAX_BET) {
            throw new IllegalArgumentException("Maximum bet per spot is " + MAX_BET);
        }
        if (seat.totalBet() + amount > seat.chips) {
            throw new IllegalArgumentException("Not enough chips");
        }
        seat.bets.put(type, newOnType);
        readyHumans.remove(userId);
    }

    public synchronized void clearBets(Long userId) {
        if (phase != Phase.BETTING) {
            throw new IllegalStateException("Betting is closed");
        }
        Seat seat = findHuman(userId);
        if (seat == null) {
            throw new IllegalStateException("You are not seated at this table");
        }
        seat.bets.clear();
        readyHumans.remove(userId);
    }

    /** Marks a human player as ready to deal; returns true if all seated humans are now ready. */
    public synchronized boolean markReady(Long userId) {
        if (phase != Phase.BETTING) {
            throw new IllegalStateException("Betting is closed");
        }
        Seat seat = findHuman(userId);
        if (seat == null) {
            throw new IllegalStateException("You are not seated at this table");
        }
        readyHumans.add(userId);
        return humanCount() > 0 && seats.stream()
                .filter(s -> !s.bot)
                .allMatch(s -> readyHumans.contains(s.userId));
    }

    // ---------------------------------------------------------------- dealing

    /**
     * Closes betting, deals the round and settles every seat.
     *
     * @return results of human seats (for persistence), or null if betting was not open
     */
    public synchronized List<SeatResult> closeBetting(long now, long resultMillis) {
        if (phase != Phase.BETTING) {
            return null;
        }
        RoundResult result = BaccaratEngine.play(shoe);
        lastRound = result;
        phase = Phase.RESULT;
        phaseEndsAt = now + resultMillis;
        this.resultMillis = resultMillis;

        List<SeatResult> humanResults = new ArrayList<>();
        boolean humanBet = false;
        for (Seat seat : seats) {
            long net = 0;
            for (Map.Entry<BetType, Long> bet : seat.bets.entrySet()) {
                net += BaccaratEngine.net(bet.getKey(), bet.getValue(), result.outcome());
            }
            boolean hadBet = !seat.bets.isEmpty();
            seat.lastNet = net;
            seat.chips += net;
            if (!seat.bot) {
                humanResults.add(new SeatResult(seat.userId, net, hadBet));
                humanBet |= hadBet;
            }
        }
        idleRounds = humanBet ? 0 : idleRounds + 1;

        history.addLast(new HistoryEntry(roundNumber, result.outcome().name(),
                result.playerTotal(), result.bankerTotal()));
        while (history.size() > MAX_HISTORY) {
            history.removeFirst();
        }
        message = switch (result.outcome()) {
            case PLAYER -> "Player wins " + result.playerTotal() + " to " + result.bankerTotal();
            case BANKER -> "Banker wins " + result.bankerTotal() + " to " + result.playerTotal();
            case TIE -> "Tie at " + result.playerTotal();
        };
        return humanResults;
    }

    /** Overrides a human seat's chip balance (after persisting settlement). */
    public synchronized void setChips(Long userId, long chips) {
        Seat seat = findHuman(userId);
        if (seat != null) {
            seat.chips = chips;
        }
    }

    public synchronized void end(String reason) {
        phase = Phase.ENDED;
        message = reason;
    }

    // ---------------------------------------------------------------- queries

    @Override
    public Long roomId() {
        return roomId;
    }

    @Override
    public GameType gameType() {
        return GameType.BACCARAT;
    }

    @Override
    public synchronized Object snapshotFor(Long viewerUserId, long now) {
        return snapshot(now);
    }

    public synchronized Phase phase() {
        return phase;
    }

    public synchronized int roundNumber() {
        return roundNumber;
    }

    public synchronized int idleRounds() {
        return idleRounds;
    }

    public synchronized GameState snapshot(long now) {
        List<SeatView> seatViews = new ArrayList<>();
        for (Seat seat : seats) {
            Map<String, Long> bets = new java.util.LinkedHashMap<>();
            seat.bets.forEach((k, v) -> bets.put(k.name(), v));
            boolean isReady = !seat.bot && readyHumans.contains(seat.userId);
            seatViews.add(new SeatView(seat.userId, seat.username, seat.displayName, seat.bot,
                    seat.chips, bets, seat.totalBet(), seat.lastNet, isReady));
        }

        RoundView roundView = null;
        if (lastRound != null && phase != Phase.BETTING) {
            roundView = new RoundView(
                    lastRound.playerCards().stream().map(CardView::of).toList(),
                    lastRound.bankerCards().stream().map(CardView::of).toList(),
                    lastRound.playerTotal(),
                    lastRound.bankerTotal(),
                    lastRound.outcome().name(),
                    lastRound.natural());
        }

        return new GameState(roomId, GameType.BACCARAT.name(), phase.name(), roundNumber, phaseEndsAt, resultMillis, now,
                MIN_BET, MAX_BET, shoe.remaining(), seatViews, roundView,
                List.copyOf(history), message);
    }
}

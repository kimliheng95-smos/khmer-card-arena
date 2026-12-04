package com.khmercardarena.khmercardarena.game;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

import com.khmercardarena.khmercardarena.game.DiceEngine.DiceBet;
import com.khmercardarena.khmercardarena.game.DiceEngine.RollResult;
import com.khmercardarena.khmercardarena.game.GameTable.HumanInfo;
import com.khmercardarena.khmercardarena.game.GameTable.SeatResult;

/** In-memory state of a 3-Dice (Sic Bo) table. */
public class DiceTable implements RoomGame {

    public static final long MIN_BET = 10;
    public static final long MAX_BET = 5000;
    public static final long BOT_START_CHIPS = 5000;
    public static final int MAX_HISTORY = 40;

    public enum Phase {
        BETTING, RESULT, ENDED
    }

    public static class Seat {
        final Long userId;
        final String username;
        final String displayName;
        final boolean bot;
        long chips;
        final Map<DiceBet, Long> bets = new EnumMap<>(DiceBet.class);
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
    }

    public record DiceSeatView(
            Long userId,
            String username,
            String displayName,
            boolean bot,
            long chips,
            Map<String, Long> bets,
            long totalBet,
            long lastNet,
            boolean ready) {
    }

    public record DiceHistoryEntry(int round, int d1, int d2, int d3, int total, String size) {
    }

    public record DiceState(
            Long roomId,
            String gameType,
            String phase,
            int roundNumber,
            long phaseEndsAt,
            long resultMillis,
            long serverTime,
            long minBet,
            long maxBet,
            RollResult roll,
            List<DiceSeatView> seats,
            List<DiceHistoryEntry> history,
            String message) {
    }

    private static final String[] BOT_NAMES = {
            "Bot Sokha", "Bot Dara", "Bot Vireak", "Bot Srey Pov", "Bot Rithy", "Bot Chenda"
    };

    private final Long roomId;
    private final boolean fillBots;
    private final Random random;
    private final List<Seat> seats = new ArrayList<>();
    private final List<Seat> botPool = new ArrayList<>();
    private final LinkedList<DiceHistoryEntry> history = new LinkedList<>();
    private final Set<Long> readyHumans = new HashSet<>();

    private Phase phase = Phase.BETTING;
    private int roundNumber = 0;
    private long phaseEndsAt;
    private long resultMillis;
    private RollResult lastRoll;
    private int idleRounds = 0;
    private String message = "";

    public DiceTable(Long roomId, boolean fillBots, Random random) {
        this.roomId = roomId;
        this.fillBots = fillBots;
        this.random = random;
        for (int i = 0; i < BOT_NAMES.length; i++) {
            botPool.add(new Seat(null, "bot" + (i + 1), BOT_NAMES[i], true, BOT_START_CHIPS));
        }
    }

    public DiceTable(Long roomId, boolean fillBots) {
        this(roomId, fillBots, new Random());
    }

    @Override
    public Long roomId() {
        return roomId;
    }

    @Override
    public GameType gameType() {
        return GameType.DICE;
    }

    @Override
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

    @Override
    public synchronized void removeHuman(Long userId) {
        seats.removeIf(s -> !s.bot && Objects.equals(s.userId, userId));
        readyHumans.remove(userId);
    }

    @Override
    public synchronized int humanCount() {
        return (int) seats.stream().filter(s -> !s.bot).count();
    }

    private Seat findHuman(Long userId) {
        return seats.stream()
                .filter(s -> !s.bot && Objects.equals(s.userId, userId))
                .findFirst()
                .orElse(null);
    }

    public synchronized void beginBetting(long now, long durationMillis) {
        roundNumber++;
        phase = Phase.BETTING;
        phaseEndsAt = now + durationMillis;
        lastRoll = null;
        readyHumans.clear();
        message = "Place your dice bets";

        for (Seat seat : seats) {
            seat.bets.clear();
            seat.lastNet = 0;
        }
        seats.stream().filter(s -> s.bot).forEach(this::botBet);
    }

    private void botBet(Seat bot) {
        if (bot.chips < MIN_BET) {
            bot.chips = BOT_START_CHIPS;
        }
        if (random.nextInt(100) >= 80) {
            return;
        }
        DiceBet[] common = {
                DiceBet.SMALL, DiceBet.BIG, DiceBet.ODD, DiceBet.EVEN,
                DiceBet.SINGLE_1, DiceBet.SINGLE_2, DiceBet.SINGLE_3,
                DiceBet.SINGLE_4, DiceBet.SINGLE_5, DiceBet.SINGLE_6,
                DiceBet.ANY_TRIPLE
        };
        DiceBet pick = common[random.nextInt(common.length)];
        long[] stakes = { 10, 50, 100, 200 };
        long amount = stakes[random.nextInt(stakes.length)];
        if (amount > bot.chips) {
            amount = MIN_BET;
        }
        bot.bets.put(pick, amount);
    }

    public synchronized void placeBet(Long userId, DiceBet type, long amount) {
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

    public synchronized List<SeatResult> closeBetting(long now, long resultMillis) {
        if (phase != Phase.BETTING) {
            return null;
        }
        RollResult roll = DiceEngine.roll(random);
        lastRoll = roll;
        phase = Phase.RESULT;
        phaseEndsAt = now + resultMillis;
        this.resultMillis = resultMillis;

        List<SeatResult> humanResults = new ArrayList<>();
        boolean humanBet = false;
        for (Seat seat : seats) {
            long net = 0;
            for (Map.Entry<DiceBet, Long> bet : seat.bets.entrySet()) {
                net += DiceEngine.net(bet.getKey(), bet.getValue(), roll);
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

        history.addLast(new DiceHistoryEntry(roundNumber, roll.d1(), roll.d2(), roll.d3(), roll.total(), roll.size()));
        while (history.size() > MAX_HISTORY) {
            history.removeFirst();
        }
        message = "Rolled " + roll.d1() + " + " + roll.d2() + " + " + roll.d3() + " = " + roll.total() + " (" + roll.size() + ")";
        return humanResults;
    }

    public synchronized void setChips(Long userId, long chips) {
        Seat seat = findHuman(userId);
        if (seat != null) {
            seat.chips = chips;
        }
    }

    @Override
    public synchronized void end(String reason) {
        phase = Phase.ENDED;
        message = reason;
    }

    public synchronized Phase phase() {
        return phase;
    }

    public synchronized int idleRounds() {
        return idleRounds;
    }

    @Override
    public synchronized Object snapshotFor(Long viewerUserId, long now) {
        List<DiceSeatView> seatViews = new ArrayList<>();
        for (Seat seat : seats) {
            Map<String, Long> bets = new LinkedHashMap<>();
            seat.bets.forEach((k, v) -> bets.put(k.name(), v));
            boolean isReady = !seat.bot && readyHumans.contains(seat.userId);
            seatViews.add(new DiceSeatView(
                    seat.userId, seat.username, seat.displayName, seat.bot,
                    seat.chips, bets, seat.totalBet(), seat.lastNet, isReady));
        }

        return new DiceState(
                roomId,
                GameType.DICE.name(),
                phase.name(),
                roundNumber,
                phaseEndsAt,
                resultMillis,
                now,
                MIN_BET,
                MAX_BET,
                phase == Phase.BETTING ? null : lastRoll,
                seatViews,
                List.copyOf(history),
                message);
    }
}

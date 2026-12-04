package com.khmercardarena.khmercardarena.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

import com.khmercardarena.khmercardarena.game.GameDtos.CardView;
import com.khmercardarena.khmercardarena.game.GameTable.HumanInfo;
import com.khmercardarena.khmercardarena.game.GameTable.SeatResult;
import com.khmercardarena.khmercardarena.game.TienLenEngine.Combo;

/**
 * In-memory state of a 2-4 player Tien Len table.
 * Each seat receives 13 cards; first player to empty their hand wins the pot.
 */
public class TienLenTable implements RoomGame {

    public static final long ANTE_CHIPS = 100;
    public static final long BOT_START_CHIPS = 5000;

    public enum Phase {
        PLAYING, RESULT, ENDED
    }

    public static class Seat {
        final Long userId;
        final String username;
        final String displayName;
        final boolean bot;
        long chips;
        final List<Card> hand = new ArrayList<>();
        boolean passed = false;
        long lastNet = 0;

        Seat(Long userId, String username, String displayName, boolean bot, long chips) {
            this.userId = userId;
            this.username = username;
            this.displayName = displayName;
            this.bot = bot;
            this.chips = chips;
        }
    }

    public record TienLenSeatView(
            Long userId,
            String username,
            String displayName,
            boolean bot,
            long chips,
            int cardCount,
            List<CardView> hand,
            boolean passed,
            long lastNet) {
    }

    public record TienLenState(
            Long roomId,
            String gameType,
            String phase,
            int roundNumber,
            long phaseEndsAt,
            long serverTime,
            int currentTurnIndex,
            int lastPlayedSeatIndex,
            String lastComboType,
            List<CardView> tableCards,
            String winnerName,
            long pot,
            List<TienLenSeatView> seats,
            String message) {
    }

    private static final String[] BOT_NAMES = {
            "Bot Sokha", "Bot Dara", "Bot Vireak", "Bot Srey Pov"
    };

    private final Long roomId;
    private final boolean fillBots;
    private final Random random;
    private final List<Seat> seats = new ArrayList<>();
    private final List<Seat> botPool = new ArrayList<>();

    private Phase phase = Phase.PLAYING;
    private int roundNumber = 0;
    private long phaseEndsAt;
    private int currentTurnIndex = 0;
    private int lastPlayedSeatIndex = -1;
    private Combo tableCombo = null;
    private String winnerName = null;
    private Long lastWinnerUserId = null;
    private String lastWinnerUsername = null;
    private long pot = 0;
    private String message = "";

    public TienLenTable(Long roomId, boolean fillBots, Random random) {
        this.roomId = roomId;
        this.fillBots = fillBots;
        this.random = random;
        for (int i = 0; i < BOT_NAMES.length; i++) {
            botPool.add(new Seat(null, "bot" + (i + 1), BOT_NAMES[i], true, BOT_START_CHIPS));
        }
    }

    public TienLenTable(Long roomId, boolean fillBots) {
        this(roomId, fillBots, new Random());
    }

    @Override
    public Long roomId() {
        return roomId;
    }

    @Override
    public GameType gameType() {
        return GameType.TIEN_LEN;
    }

    @Override
    public boolean hasHiddenHands() {
        return true;
    }

    @Override
    public synchronized void syncSeats(List<HumanInfo> humans, int maxPlayers) {
        seats.removeIf(s -> !s.bot && humans.stream().noneMatch(h -> Objects.equals(h.userId(), s.userId)));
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
            int target = Math.min(4, maxPlayers);
            int free = Math.max(0, target - humans.size());
            for (int i = 0; i < free && i < botPool.size(); i++) {
                seats.add(botPool.get(i));
            }
        }
        if (seats.isEmpty()) {
            currentTurnIndex = 0;
        } else if (currentTurnIndex >= seats.size()) {
            currentTurnIndex = currentTurnIndex % seats.size();
        }
    }

    @Override
    public synchronized void removeHuman(Long userId) {
        int idx = -1;
        for (int i = 0; i < seats.size(); i++) {
            if (!seats.get(i).bot && Objects.equals(seats.get(i).userId, userId)) {
                idx = i;
                break;
            }
        }
        if (idx >= 0) {
            seats.remove(idx);
            if (!seats.isEmpty()) {
                if (idx < currentTurnIndex) {
                    currentTurnIndex--;
                } else if (currentTurnIndex >= seats.size()) {
                    currentTurnIndex = 0;
                }
                if (lastPlayedSeatIndex == idx) {
                    lastPlayedSeatIndex = -1;
                    tableCombo = null;
                } else if (idx < lastPlayedSeatIndex) {
                    lastPlayedSeatIndex--;
                }
            }
        }
    }

    @Override
    public synchronized int humanCount() {
        return (int) seats.stream().filter(s -> !s.bot).count();
    }

    @Override
    public synchronized void end(String reason) {
        phase = Phase.ENDED;
        message = reason;
    }

    /** Deals 13 cards to each seat (2..4 seats) using a shuffled 52-card deck. */
    public synchronized void startRound(long now, long turnMillis) {
        startRoundWithDeck(TienLenEngine.shuffledDeck(random), now, turnMillis);
    }

    synchronized void startRoundWithDeck(List<Card> deck, long now, long turnMillis) {
        if (seats.size() < 2) {
            throw new IllegalStateException("Need at least 2 players (or enable bots) to play Tien Len");
        }
        roundNumber++;
        phase = Phase.PLAYING;
        phaseEndsAt = now + turnMillis;
        tableCombo = null;
        lastPlayedSeatIndex = -1;
        winnerName = null;
        pot = ANTE_CHIPS * seats.size();

        int cardCursor = 0;
        for (Seat seat : seats) {
            if (seat.bot && seat.chips < ANTE_CHIPS) {
                seat.chips = BOT_START_CHIPS;
            }
            seat.hand.clear();
            seat.passed = false;
            seat.lastNet = 0;
            seat.hand.addAll(TienLenEngine.sortCards(deck.subList(cardCursor, cardCursor + 13)));
            cardCursor += 13;
        }

        // First round: holder of the weakest card starts; later rounds: last winner starts
        currentTurnIndex = findStarterIndex();
        message = seats.get(currentTurnIndex).displayName + "'s turn";
    }

    private int findStarterIndex() {
        if (lastWinnerUsername != null) {
            for (int i = 0; i < seats.size(); i++) {
                Seat s = seats.get(i);
                if ((lastWinnerUserId != null && Objects.equals(lastWinnerUserId, s.userId))
                        || lastWinnerUsername.equals(s.username)) {
                    return i;
                }
            }
        }
        int bestIdx = 0;
        int bestStrength = Integer.MAX_VALUE;
        for (int i = 0; i < seats.size(); i++) {
            int s = TienLenEngine.strength(seats.get(i).hand.get(0));
            if (s < bestStrength) {
                bestStrength = s;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    public synchronized boolean isBotTurn() {
        return phase == Phase.PLAYING && !seats.isEmpty() && seats.get(currentTurnIndex).bot;
    }

    public synchronized Phase phase() {
        return phase;
    }

    /** Plays the given cards from the current human player's hand. Returns settlement results if round finished. */
    public synchronized List<SeatResult> playCards(Long userId, List<Card> cards, long now, long turnMillis, long resultMillis) {
        if (phase != Phase.PLAYING) {
            throw new IllegalStateException("Round is not active");
        }
        Seat current = seats.get(currentTurnIndex);
        if (current.bot || !Objects.equals(current.userId, userId)) {
            throw new IllegalStateException("It is not your turn");
        }
        return executePlay(current, cards, now, turnMillis, resultMillis);
    }

    public synchronized List<SeatResult> pass(Long userId, long now, long turnMillis) {
        if (phase != Phase.PLAYING) {
            throw new IllegalStateException("Round is not active");
        }
        Seat current = seats.get(currentTurnIndex);
        if (current.bot || !Objects.equals(current.userId, userId)) {
            throw new IllegalStateException("It is not your turn");
        }
        if (tableCombo == null || lastPlayedSeatIndex == currentTurnIndex) {
            throw new IllegalStateException("You lead this trick and cannot pass");
        }
        executePass(current, now, turnMillis);
        return null;
    }

    /** Executes one bot step or handles turn timeout; returns settlement if round finished. */
    public synchronized List<SeatResult> stepAutomatedTurn(long now, long turnMillis, long resultMillis) {
        if (phase != Phase.PLAYING || seats.isEmpty()) {
            return null;
        }
        Seat current = seats.get(currentTurnIndex);
        Combo activeTable = (lastPlayedSeatIndex == currentTurnIndex) ? null : tableCombo;
        Combo move = TienLenEngine.chooseMove(current.hand, activeTable);
        if (move != null) {
            return executePlay(current, move.cards(), now, turnMillis, resultMillis);
        }
        if (activeTable == null) {
            return executePlay(current, List.of(current.hand.get(0)), now, turnMillis, resultMillis);
        }
        executePass(current, now, turnMillis);
        return null;
    }

    private List<SeatResult> executePlay(Seat seat, List<Card> playedRaw, long now, long turnMillis, long resultMillis) {
        Combo combo = TienLenEngine.evaluate(playedRaw);
        Combo activeTable = (lastPlayedSeatIndex == currentTurnIndex) ? null : tableCombo;
        if (!TienLenEngine.canBeat(combo, activeTable)) {
            throw new IllegalArgumentException("Cards do not beat the current table play");
        }

        // Verify player actually holds all those cards
        Set<Integer> handStrengths = new HashSet<>();
        for (Card c : seat.hand) {
            handStrengths.add(TienLenEngine.strength(c));
        }
        for (Card c : combo.cards()) {
            if (!handStrengths.contains(TienLenEngine.strength(c))) {
                throw new IllegalArgumentException("You do not hold those cards");
            }
        }
        // Remove played cards from hand
        Set<Integer> playedStrengths = new HashSet<>();
        for (Card c : combo.cards()) {
            playedStrengths.add(TienLenEngine.strength(c));
        }
        seat.hand.removeIf(c -> playedStrengths.contains(TienLenEngine.strength(c)));

        tableCombo = combo;
        lastPlayedSeatIndex = currentTurnIndex;

        if (seat.hand.isEmpty()) {
            return finishRound(seat, now, resultMillis);
        }

        advanceTurn(now, turnMillis);
        return null;
    }

    private void executePass(Seat seat, long now, long turnMillis) {
        seat.passed = true;
        advanceTurn(now, turnMillis);
    }

    private void advanceTurn(long now, long turnMillis) {
        int count = seats.size();
        for (int step = 1; step <= count; step++) {
            int nextIdx = (currentTurnIndex + step) % count;
            if (nextIdx == lastPlayedSeatIndex) {
                // Everyone else passed: trick clears, lastPlayedSeatIndex leads freely
                tableCombo = null;
                for (Seat s : seats) {
                    s.passed = false;
                }
                currentTurnIndex = nextIdx;
                phaseEndsAt = now + turnMillis;
                message = seats.get(currentTurnIndex).displayName + " wins the trick and leads";
                return;
            }
            if (!seats.get(nextIdx).passed) {
                currentTurnIndex = nextIdx;
                phaseEndsAt = now + turnMillis;
                message = seats.get(currentTurnIndex).displayName + "'s turn";
                return;
            }
        }
    }

    private List<SeatResult> finishRound(Seat winner, long now, long resultMillis) {
        phase = Phase.RESULT;
        phaseEndsAt = now + resultMillis;
        winnerName = winner.displayName;
        lastWinnerUserId = winner.userId;
        lastWinnerUsername = winner.username;

        long winnerGain = ANTE_CHIPS * (seats.size() - 1);
        List<SeatResult> results = new ArrayList<>();
        for (Seat s : seats) {
            long net = (s == winner) ? winnerGain : -ANTE_CHIPS;
            s.lastNet = net;
            s.chips += net;
            if (!s.bot) {
                results.add(new SeatResult(s.userId, net, true));
            }
        }
        message = winner.displayName + " wins the round!";
        return results;
    }

    public synchronized void setChips(Long userId, long chips) {
        Seat seat = findHuman(userId);
        if (seat != null) {
            seat.chips = chips;
        }
    }

    private Seat findHuman(Long userId) {
        return seats.stream()
                .filter(s -> !s.bot && Objects.equals(s.userId, userId))
                .findFirst()
                .orElse(null);
    }

    @Override
    public synchronized Object snapshotFor(Long viewerUserId, long now) {
        boolean revealAll = phase == Phase.RESULT || phase == Phase.ENDED;
        List<TienLenSeatView> views = new ArrayList<>();
        for (Seat s : seats) {
            boolean showHand = revealAll || (!s.bot && viewerUserId != null && Objects.equals(viewerUserId, s.userId));
            List<CardView> handView = showHand
                    ? s.hand.stream().map(CardView::of).toList()
                    : null;
            views.add(new TienLenSeatView(
                    s.userId,
                    s.username,
                    s.displayName,
                    s.bot,
                    s.chips,
                    s.hand.size(),
                    handView,
                    s.passed,
                    s.lastNet));
        }

        List<CardView> tableCardViews = tableCombo == null
                ? List.of()
                : tableCombo.cards().stream().map(CardView::of).toList();
        String comboName = tableCombo == null ? null : tableCombo.type().name();

        return new TienLenState(
                roomId,
                GameType.TIEN_LEN.name(),
                phase.name(),
                roundNumber,
                phaseEndsAt,
                now,
                currentTurnIndex,
                lastPlayedSeatIndex,
                comboName,
                tableCardViews,
                winnerName,
                pot,
                views,
                message);
    }
}

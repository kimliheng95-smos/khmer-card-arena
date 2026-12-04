package com.khmercardarena.khmercardarena.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

import com.khmercardarena.khmercardarena.game.GameDtos.CardView;
import com.khmercardarena.khmercardarena.game.GameTable.HumanInfo;
import com.khmercardarena.khmercardarena.game.GameTable.SeatResult;
import com.khmercardarena.khmercardarena.game.PokDengEngine.HandEval;

/**
 * In-memory state of a 2-6 player Pok Deng (3-Card PvP) table.
 * Each seat receives 2 private cards, can Hit (draw 3rd card) or Stand,
 * and highest hand wins the pot directly from the other players.
 */
public class PokDengTable implements RoomGame {

    public static final long ANTE_CHIPS = 100;
    public static final long BOT_START_CHIPS = 5000;

    public enum Phase {
        ACTION, RESULT, ENDED
    }

    public static class Seat {
        final Long userId;
        final String username;
        final String displayName;
        final boolean bot;
        long chips;
        final List<Card> hand = new ArrayList<>();
        boolean stood = false;
        boolean winner = false;
        String handLabel = "";
        int points = 0;
        long lastNet = 0;

        Seat(Long userId, String username, String displayName, boolean bot, long chips) {
            this.userId = userId;
            this.username = username;
            this.displayName = displayName;
            this.bot = bot;
            this.chips = chips;
        }
    }

    public record PokDengSeatView(
            Long userId,
            String username,
            String displayName,
            boolean bot,
            long chips,
            int cardCount,
            List<CardView> hand,
            int points,
            String handLabel,
            boolean stood,
            boolean winner,
            long lastNet) {
    }

    public record PokDengState(
            Long roomId,
            String gameType,
            String phase,
            int roundNumber,
            long phaseEndsAt,
            long serverTime,
            long ante,
            long pot,
            List<PokDengSeatView> seats,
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
    private final List<Card> deck = new ArrayList<>();

    private Phase phase = Phase.ACTION;
    private int roundNumber = 0;
    private long phaseEndsAt;
    private long pot = 0;
    private String message = "";

    public PokDengTable(Long roomId, boolean fillBots, Random random) {
        this.roomId = roomId;
        this.fillBots = fillBots;
        this.random = random;
        for (int i = 0; i < BOT_NAMES.length; i++) {
            botPool.add(new Seat(null, "bot" + (i + 1), BOT_NAMES[i], true, BOT_START_CHIPS));
        }
    }

    public PokDengTable(Long roomId, boolean fillBots) {
        this(roomId, fillBots, new Random());
    }

    @Override
    public Long roomId() {
        return roomId;
    }

    @Override
    public GameType gameType() {
        return GameType.POK_DENG;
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
            int free = Math.max(0, maxPlayers - humans.size());
            for (int i = 0; i < free && i < botPool.size(); i++) {
                seats.add(botPool.get(i));
            }
        }
    }

    @Override
    public synchronized void removeHuman(Long userId) {
        seats.removeIf(s -> !s.bot && Objects.equals(s.userId, userId));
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

    public synchronized Phase phase() {
        return phase;
    }

    /** Deals 2 private cards to each seat; returns true if all humans are already auto-stood (Pok 8/9). */
    public synchronized boolean startRound(long now, long actionMillis) {
        if (seats.size() < 2) {
            throw new IllegalStateException("Need at least 2 players (or enable bots) to play Pok Deng");
        }
        deck.clear();
        deck.addAll(TienLenEngine.shuffledDeck(random));
        roundNumber++;
        phase = Phase.ACTION;
        phaseEndsAt = now + actionMillis;
        pot = ANTE_CHIPS * seats.size();
        message = "Hit (draw 3rd card) or Stand!";

        for (Seat seat : seats) {
            if (seat.bot && seat.chips < ANTE_CHIPS) {
                seat.chips = BOT_START_CHIPS;
            }
            seat.hand.clear();
            seat.stood = false;
            seat.winner = false;
            seat.lastNet = 0;
            seat.hand.add(draw());
            seat.hand.add(draw());
            HandEval eval = PokDengEngine.evaluate(seat.hand);
            seat.points = eval.points();
            seat.handLabel = eval.label();
            // Natural Pok 8 / Pok 9 stands automatically
            if (eval.points() >= 8) {
                seat.stood = true;
            }
        }

        // Bots act immediately (draw on <= 4 points, stand on >= 5)
        for (Seat seat : seats) {
            if (seat.bot && !seat.stood) {
                if (seat.points <= 4) {
                    seat.hand.add(draw());
                    HandEval eval = PokDengEngine.evaluate(seat.hand);
                    seat.points = eval.points();
                    seat.handLabel = eval.label();
                }
                seat.stood = true;
            }
        }
        return allHumansStood();
    }

    public synchronized boolean hit(Long userId) {
        if (phase != Phase.ACTION) {
            throw new IllegalStateException("Action phase is closed");
        }
        Seat seat = findHuman(userId);
        if (seat == null) {
            throw new IllegalStateException("You are not seated at this table");
        }
        if (seat.stood || seat.hand.size() >= 3) {
            throw new IllegalStateException("You already stood");
        }
        seat.hand.add(draw());
        HandEval eval = PokDengEngine.evaluate(seat.hand);
        seat.points = eval.points();
        seat.handLabel = eval.label();
        seat.stood = true;
        return allHumansStood();
    }

    public synchronized boolean stand(Long userId) {
        if (phase != Phase.ACTION) {
            throw new IllegalStateException("Action phase is closed");
        }
        Seat seat = findHuman(userId);
        if (seat == null) {
            throw new IllegalStateException("You are not seated at this table");
        }
        seat.stood = true;
        return allHumansStood();
    }

    private boolean allHumansStood() {
        return humanCount() > 0 && seats.stream()
                .filter(s -> !s.bot)
                .allMatch(s -> s.stood);
    }

    public synchronized List<SeatResult> showdown(long now, long resultMillis) {
        if (phase != Phase.ACTION) {
            return null;
        }
        phase = Phase.RESULT;
        phaseEndsAt = now + resultMillis;

        List<HandEval> evals = new ArrayList<>(seats.size());
        HandEval best = null;
        for (Seat s : seats) {
            s.stood = true;
            HandEval ev = PokDengEngine.evaluate(s.hand);
            s.points = ev.points();
            s.handLabel = ev.label();
            evals.add(ev);
            if (best == null || ev.compareTo(best) > 0) {
                best = ev;
            }
        }

        List<Seat> winners = new ArrayList<>();
        for (int i = 0; i < seats.size(); i++) {
            if (evals.get(i).compareTo(best) == 0) {
                seats.get(i).winner = true;
                winners.add(seats.get(i));
            }
        }

        long totalPot = ANTE_CHIPS * seats.size();
        long share = totalPot / winners.size();
        List<SeatResult> results = new ArrayList<>();
        for (Seat s : seats) {
            long net = s.winner ? (share - ANTE_CHIPS) : -ANTE_CHIPS;
            s.lastNet = net;
            s.chips += net;
            if (!s.bot) {
                results.add(new SeatResult(s.userId, net, true));
            }
        }

        if (winners.size() == 1) {
            message = winners.get(0).displayName + " wins with " + winners.get(0).handLabel + "!";
        } else {
            message = "Tie split (" + best.label() + ") between " + winners.size() + " players!";
        }
        return results;
    }

    public synchronized void setChips(Long userId, long chips) {
        Seat seat = findHuman(userId);
        if (seat != null) {
            seat.chips = chips;
        }
    }

    private Card draw() {
        return deck.remove(deck.size() - 1);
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
        List<PokDengSeatView> views = new ArrayList<>();
        for (Seat s : seats) {
            boolean show = revealAll || (!s.bot && viewerUserId != null && Objects.equals(viewerUserId, s.userId));
            List<CardView> handView = show
                    ? s.hand.stream().map(CardView::of).toList()
                    : null;
            views.add(new PokDengSeatView(
                    s.userId,
                    s.username,
                    s.displayName,
                    s.bot,
                    s.chips,
                    s.hand.size(),
                    handView,
                    show ? s.points : -1,
                    show ? s.handLabel : (s.stood ? "Ready" : "Deciding…"),
                    s.stood,
                    s.winner,
                    s.lastNet));
        }

        return new PokDengState(
                roomId,
                GameType.POK_DENG.name(),
                phase.name(),
                roundNumber,
                phaseEndsAt,
                now,
                ANTE_CHIPS,
                pot,
                views,
                message);
    }
}

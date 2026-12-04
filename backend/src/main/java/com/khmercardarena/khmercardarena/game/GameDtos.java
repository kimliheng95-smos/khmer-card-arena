package com.khmercardarena.khmercardarena.game;

import java.util.List;
import java.util.Map;

/** Data transfer objects sent to clients (REST and WebSocket). */
public final class GameDtos {

    private GameDtos() {
    }

    public record CardView(String rank, String suit, int value) {
        static CardView of(Card card) {
            return new CardView(card.rank().symbol(), card.suit().name(), card.value());
        }
    }

    public record RoundView(
            List<CardView> playerCards,
            List<CardView> bankerCards,
            int playerTotal,
            int bankerTotal,
            String outcome,
            boolean natural) {
    }

    public record SeatView(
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

    public record HistoryEntry(int round, String outcome, int playerTotal, int bankerTotal) {
    }

    public record GameState(
            Long roomId,
            String gameType,
            String phase,
            int roundNumber,
            long phaseEndsAt,
            long resultMillis,
            long serverTime,
            long minBet,
            long maxBet,
            int shoeRemaining,
            List<SeatView> seats,
            RoundView round,
            List<HistoryEntry> history,
            String message) {
    }

    public record RoomEvent(String type, String status) {
    }

    public record ChatMessage(
            Long userId,
            String username,
            String displayName,
            String text,
            long sentAt) {
    }

    // Requests
    public record BetRequest(String betType, long amount) {
    }

    public record StartGameRequest(boolean fillBots) {
    }

    public record ChatRequest(String text) {
    }

    public record CardRef(String rank, String suit) {
        public Card toCard() {
            if (rank == null || suit == null) {
                throw new IllegalArgumentException("Card rank and suit are required");
            }
            Card.Suit s = Card.Suit.valueOf(suit.trim().toUpperCase());
            String rRaw = rank.trim().toUpperCase();
            for (Card.Rank r : Card.Rank.values()) {
                if (r.symbol().equalsIgnoreCase(rRaw) || r.name().equalsIgnoreCase(rRaw)) {
                    return new Card(r, s);
                }
            }
            throw new IllegalArgumentException("Unknown card rank: " + rank);
        }
    }

    public record TienLenPlayRequest(List<CardRef> cards) {
    }
}

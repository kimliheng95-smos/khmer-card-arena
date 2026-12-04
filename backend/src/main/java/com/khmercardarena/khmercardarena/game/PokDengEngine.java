package com.khmercardarena.khmercardarena.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure Pok Deng (Khmer/Thai 3-card PvP) hand evaluation:
 * Rank order from strongest to weakest:
 * POK_9 (2 cards = 9) > POK_8 (2 cards = 8) > THREE_OF_A_KIND > STRAIGHT_FLUSH
 * > STRAIGHT > THREE_FACE > FLUSH > POINTS (9..0).
 */
public final class PokDengEngine {

    private PokDengEngine() {
    }

    public enum HandCategory {
        POINTS(0, "Points"),
        FLUSH(1, "Flush"),
        THREE_FACE(2, "Three Face"),
        STRAIGHT(3, "Straight"),
        STRAIGHT_FLUSH(4, "Straight Flush"),
        THREE_OF_A_KIND(5, "Three of a Kind"),
        POK_8(6, "Pok 8"),
        POK_9(7, "Pok 9");

        private final int rank;
        private final String label;

        HandCategory(int rank, String label) {
            this.rank = rank;
            this.label = label;
        }

        public int rank() {
            return rank;
        }

        public String label() {
            return label;
        }
    }

    public record HandEval(HandCategory category, int points, int highCardStrength, String label)
            implements Comparable<HandEval> {

        @Override
        public int compareTo(HandEval other) {
            int cmp = Integer.compare(this.category.rank(), other.category.rank());
            if (cmp != 0) return cmp;
            cmp = Integer.compare(this.points, other.points);
            if (cmp != 0) return cmp;
            return Integer.compare(this.highCardStrength, other.highCardStrength);
        }
    }

    public static int points(List<Card> cards) {
        int sum = 0;
        for (Card c : cards) {
            sum += c.value();
        }
        return sum % 10;
    }

    private static int faceOrder(Card.Rank rank) {
        return switch (rank) {
            case ACE -> 1;
            case TWO -> 2;
            case THREE -> 3;
            case FOUR -> 4;
            case FIVE -> 5;
            case SIX -> 6;
            case SEVEN -> 7;
            case EIGHT -> 8;
            case NINE -> 9;
            case TEN -> 10;
            case JACK -> 11;
            case QUEEN -> 12;
            case KING -> 13;
        };
    }

    private static int cardStrength(Card c) {
        int s = switch (c.suit()) {
            case SPADES -> 0;
            case CLUBS -> 1;
            case DIAMONDS -> 2;
            case HEARTS -> 3;
        };
        int r = c.rank() == Card.Rank.ACE ? 14 : faceOrder(c.rank());
        return r * 4 + s;
    }

    public static HandEval evaluate(List<Card> cards) {
        int pts = points(cards);
        int high = cards.stream().mapToInt(PokDengEngine::cardStrength).max().orElse(0);
        boolean sameSuit = cards.stream().map(Card::suit).distinct().count() == 1;

        if (cards.size() == 2) {
            if (pts == 9) {
                return new HandEval(HandCategory.POK_9, 9, high, sameSuit ? "Pok 9 Double" : "Pok 9");
            }
            if (pts == 8) {
                return new HandEval(HandCategory.POK_8, 8, high, sameSuit ? "Pok 8 Double" : "Pok 8");
            }
            if (sameSuit) {
                return new HandEval(HandCategory.FLUSH, pts, high, "Flush " + pts);
            }
            return new HandEval(HandCategory.POINTS, pts, high, pts + " Points");
        }

        // 3 cards
        boolean threeKind = cards.stream().map(Card::rank).distinct().count() == 1;
        if (threeKind) {
            return new HandEval(HandCategory.THREE_OF_A_KIND, pts, high, "Three of a Kind");
        }

        boolean straight = isThreeCardStraight(cards);
        if (straight && sameSuit) {
            return new HandEval(HandCategory.STRAIGHT_FLUSH, pts, high, "Straight Flush");
        }
        if (straight) {
            return new HandEval(HandCategory.STRAIGHT, pts, high, "Straight");
        }

        boolean threeFace = cards.stream().allMatch(c ->
                c.rank() == Card.Rank.JACK || c.rank() == Card.Rank.QUEEN || c.rank() == Card.Rank.KING);
        if (threeFace) {
            return new HandEval(HandCategory.THREE_FACE, pts, high, "Three Face");
        }

        if (sameSuit) {
            return new HandEval(HandCategory.FLUSH, pts, high, "Flush " + pts);
        }
        return new HandEval(HandCategory.POINTS, pts, high, pts + " Points");
    }

    private static boolean isThreeCardStraight(List<Card> cards) {
        if (cards.size() != 3) return false;
        List<Integer> vals = new ArrayList<>(cards.stream().map(c -> faceOrder(c.rank())).toList());
        vals.sort(Comparator.naturalOrder());
        if (vals.get(0) + 1 == vals.get(1) && vals.get(1) + 1 == vals.get(2)) {
            return true;
        }
        // Q-K-A straight
        return vals.get(0) == 1 && vals.get(1) == 12 && vals.get(2) == 13;
    }
}

package com.khmercardarena.khmercardarena.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure Tien Len (13-card shedding) rules:
 * Rank order: 3 < 4 < 5 < 6 < 7 < 8 < 9 < 10 < J < Q < K < A < 2.
 * Suit order: SPADES < CLUBS < DIAMONDS < HEARTS.
 */
public final class TienLenEngine {

    private TienLenEngine() {
    }

    public enum ComboType {
        SINGLE,
        PAIR,
        TRIPLE,
        FOUR_OF_A_KIND,
        STRAIGHT,
        CONSECUTIVE_PAIRS
    }

    public record Combo(ComboType type, int size, int topRank, int topStrength, List<Card> cards) {
    }

    /** Rank strength 0 (3) .. 12 (2). */
    public static int rankValue(Card.Rank rank) {
        return switch (rank) {
            case THREE -> 0;
            case FOUR -> 1;
            case FIVE -> 2;
            case SIX -> 3;
            case SEVEN -> 4;
            case EIGHT -> 5;
            case NINE -> 6;
            case TEN -> 7;
            case JACK -> 8;
            case QUEEN -> 9;
            case KING -> 10;
            case ACE -> 11;
            case TWO -> 12;
        };
    }

    /** Suit strength 0 (♠) < 1 (♣) < 2 (♦) < 3 (♥). */
    public static int suitValue(Card.Suit suit) {
        return switch (suit) {
            case SPADES -> 0;
            case CLUBS -> 1;
            case DIAMONDS -> 2;
            case HEARTS -> 3;
        };
    }

    public static int strength(Card card) {
        return rankValue(card.rank()) * 4 + suitValue(card.suit());
    }

    public static List<Card> sortCards(List<Card> cards) {
        List<Card> sorted = new ArrayList<>(cards);
        sorted.sort(Comparator.comparingInt(TienLenEngine::strength));
        return sorted;
    }

    /** Validates and classifies a played set of cards, or throws IllegalArgumentException. */
    public static Combo evaluate(List<Card> rawCards) {
        if (rawCards == null || rawCards.isEmpty()) {
            throw new IllegalArgumentException("Select at least one card to play");
        }
        List<Card> cards = sortCards(rawCards);
        int n = cards.size();

        // Check duplicate cards in the same play
        for (int i = 1; i < n; i++) {
            if (strength(cards.get(i)) == strength(cards.get(i - 1))) {
                throw new IllegalArgumentException("Duplicate card in play");
            }
        }

        Card top = cards.get(n - 1);
        int topRank = rankValue(top.rank());
        int topStrength = strength(top);

        if (n == 1) {
            return new Combo(ComboType.SINGLE, 1, topRank, topStrength, List.copyOf(cards));
        }

        boolean allSameRank = cards.stream().allMatch(c -> rankValue(c.rank()) == topRank);
        if (allSameRank) {
            ComboType type = switch (n) {
                case 2 -> ComboType.PAIR;
                case 3 -> ComboType.TRIPLE;
                case 4 -> ComboType.FOUR_OF_A_KIND;
                default -> throw new IllegalArgumentException("Invalid card combination");
            };
            return new Combo(type, n, topRank, topStrength, List.copyOf(cards));
        }

        // Straight: 3+ consecutive single ranks, no 2s allowed (topRank <= 11)
        if (n >= 3 && topRank < 12) {
            boolean straight = true;
            for (int i = 1; i < n; i++) {
                if (rankValue(cards.get(i).rank()) != rankValue(cards.get(i - 1).rank()) + 1) {
                    straight = false;
                    break;
                }
            }
            if (straight) {
                return new Combo(ComboType.STRAIGHT, n, topRank, topStrength, List.copyOf(cards));
            }
        }

        // Consecutive pairs: 3+ pairs (6, 8, 10, ... cards), no 2s allowed
        if (n >= 6 && n % 2 == 0 && topRank < 12) {
            boolean pairsSeq = true;
            for (int i = 0; i < n; i += 2) {
                int r = rankValue(cards.get(i).rank());
                if (rankValue(cards.get(i + 1).rank()) != r) {
                    pairsSeq = false;
                    break;
                }
                if (i >= 2 && r != rankValue(cards.get(i - 2).rank()) + 1) {
                    pairsSeq = false;
                    break;
                }
            }
            if (pairsSeq) {
                return new Combo(ComboType.CONSECUTIVE_PAIRS, n, topRank, topStrength, List.copyOf(cards));
            }
        }

        throw new IllegalArgumentException("Invalid Tien Len combination");
    }

    /** Returns true if play beats current (or current is null). */
    public static boolean canBeat(Combo play, Combo current) {
        if (current == null) {
            return true;
        }
        // Standard comparison: same type and size
        if (play.type() == current.type() && play.size() == current.size()) {
            return play.topStrength() > current.topStrength();
        }
        // Bomb / Chặt rules
        if (current.type() == ComboType.SINGLE && current.topRank() == 12) {
            // Single 2 beaten by 3+ consecutive pairs or 4-of-a-kind
            return play.type() == ComboType.FOUR_OF_A_KIND
                    || (play.type() == ComboType.CONSECUTIVE_PAIRS && play.size() >= 6);
        }
        if (current.type() == ComboType.PAIR && current.topRank() == 12) {
            // Pair of 2s beaten by 4-of-a-kind or 4+ consecutive pairs
            return play.type() == ComboType.FOUR_OF_A_KIND
                    || (play.type() == ComboType.CONSECUTIVE_PAIRS && play.size() >= 8);
        }
        if (current.type() == ComboType.CONSECUTIVE_PAIRS && current.size() == 6) {
            // 3 consecutive pairs beaten by 4-of-a-kind or 4+ consecutive pairs
            return play.type() == ComboType.FOUR_OF_A_KIND
                    || (play.type() == ComboType.CONSECUTIVE_PAIRS && play.size() >= 8);
        }
        if (current.type() == ComboType.FOUR_OF_A_KIND) {
            // 4-of-a-kind beaten by 4+ consecutive pairs
            return play.type() == ComboType.CONSECUTIVE_PAIRS && play.size() >= 8;
        }
        return false;
    }

    /** Picks a valid move from hand (lowest valid play), or null to pass. */
    public static Combo chooseMove(List<Card> hand, Combo current) {
        if (hand == null || hand.isEmpty()) {
            return null;
        }
        List<Card> sorted = sortCards(hand);
        if (current == null) {
            // When leading, try a low straight or pair/triple first, else lowest single
            Combo straight = findLowestStraight(sorted, 3, -1);
            if (straight != null) {
                return straight;
            }
            Combo pair = findLowestGroup(sorted, 2, -1);
            if (pair != null && rankValue(pair.cards().get(0).rank()) < 10) {
                return pair;
            }
            return evaluate(List.of(sorted.get(0)));
        }

        // Otherwise find lowest combo beating current
        return switch (current.type()) {
            case SINGLE -> {
                for (Card card : sorted) {
                    if (strength(card) > current.topStrength()) {
                        yield evaluate(List.of(card));
                    }
                }
                if (current.topRank() == 12) {
                    Combo bomb = findLowestGroup(sorted, 4, -1);
                    if (bomb != null) {
                        yield bomb;
                    }
                }
                yield null;
            }
            case PAIR -> {
                Combo pair = findLowestGroup(sorted, 2, current.topStrength());
                if (pair != null) {
                    yield pair;
                }
                if (current.topRank() == 12) {
                    yield findLowestGroup(sorted, 4, -1);
                }
                yield null;
            }
            case TRIPLE -> findLowestGroup(sorted, 3, current.topStrength());
            case FOUR_OF_A_KIND -> findLowestGroup(sorted, 4, current.topStrength());
            case STRAIGHT -> findLowestStraight(sorted, current.size(), current.topStrength());
            case CONSECUTIVE_PAIRS -> {
                if (current.size() == 6) {
                    Combo same = findLowestConsecutivePairs(sorted, 6, current.topStrength());
                    if (same != null) {
                        yield same;
                    }
                    yield findLowestGroup(sorted, 4, -1);
                }
                yield findLowestConsecutivePairs(sorted, current.size(), current.topStrength());
            }
        };
    }

    private static Combo findLowestGroup(List<Card> sorted, int size, int minTopStrength) {
        Map<Integer, List<Card>> byRank = new LinkedHashMap<>();
        for (Card c : sorted) {
            byRank.computeIfAbsent(rankValue(c.rank()), k -> new ArrayList<>()).add(c);
        }
        for (List<Card> group : byRank.values()) {
            if (group.size() >= size) {
                // Check all subsets of size or start with highest if needed
                for (int i = 0; i <= group.size() - size; i++) {
                    List<Card> pick = group.subList(i, i + size);
                    if (strength(pick.get(size - 1)) > minTopStrength) {
                        return evaluate(pick);
                    }
                }
                // Try pairing lowest + highest in a larger group (e.g., 3-of-a-kind with high suit)
                List<Card> highPick = new ArrayList<>();
                highPick.addAll(group.subList(0, size - 1));
                highPick.add(group.get(group.size() - 1));
                if (strength(highPick.get(size - 1)) > minTopStrength) {
                    return evaluate(highPick);
                }
            }
        }
        return null;
    }

    private static Combo findLowestStraight(List<Card> sorted, int length, int minTopStrength) {
        Map<Integer, List<Card>> byRank = new LinkedHashMap<>();
        for (Card c : sorted) {
            int r = rankValue(c.rank());
            if (r < 12) { // no 2s in straights
                byRank.computeIfAbsent(r, k -> new ArrayList<>()).add(c);
            }
        }
        for (int start = 0; start <= 12 - length; start++) {
            boolean ok = true;
            for (int offset = 0; offset < length; offset++) {
                if (!byRank.containsKey(start + offset)) {
                    ok = false;
                    break;
                }
            }
            if (!ok) {
                continue;
            }
            List<Card> lastRankCards = byRank.get(start + length - 1);
            for (Card topCard : lastRankCards) {
                if (strength(topCard) > minTopStrength) {
                    List<Card> straight = new ArrayList<>();
                    for (int offset = 0; offset < length - 1; offset++) {
                        straight.add(byRank.get(start + offset).get(0));
                    }
                    straight.add(topCard);
                    return evaluate(straight);
                }
            }
        }
        return null;
    }

    private static Combo findLowestConsecutivePairs(List<Card> sorted, int totalCards, int minTopStrength) {
        int pairs = totalCards / 2;
        Map<Integer, List<Card>> byRank = new LinkedHashMap<>();
        for (Card c : sorted) {
            int r = rankValue(c.rank());
            if (r < 12 && byRank.computeIfAbsent(r, k -> new ArrayList<>()).size() < 4) {
                byRank.get(r).add(c);
            }
        }
        for (int start = 0; start <= 12 - pairs; start++) {
            boolean ok = true;
            for (int offset = 0; offset < pairs; offset++) {
                List<Card> g = byRank.get(start + offset);
                if (g == null || g.size() < 2) {
                    ok = false;
                    break;
                }
            }
            if (!ok) {
                continue;
            }
            List<Card> topGroup = byRank.get(start + pairs - 1);
            Card bestTop = topGroup.get(topGroup.size() - 1);
            if (strength(bestTop) > minTopStrength) {
                List<Card> seq = new ArrayList<>();
                for (int offset = 0; offset < pairs - 1; offset++) {
                    List<Card> g = byRank.get(start + offset);
                    seq.add(g.get(0));
                    seq.add(g.get(1));
                }
                seq.add(topGroup.get(0));
                seq.add(bestTop);
                return evaluate(seq);
            }
        }
        return null;
    }

    /** Creates a shuffled single 52-card deck. */
    public static List<Card> shuffledDeck(java.util.Random random) {
        List<Card> deck = new ArrayList<>(52);
        for (Card.Suit suit : Card.Suit.values()) {
            for (Card.Rank rank : Card.Rank.values()) {
                deck.add(new Card(rank, suit));
            }
        }
        Collections.shuffle(deck, random);
        return deck;
    }
}

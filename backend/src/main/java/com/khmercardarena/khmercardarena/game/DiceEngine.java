package com.khmercardarena.khmercardarena.game;

import java.util.Random;

/** Pure 3-Dice (Sic Bo / Khmer Dice) rules and payouts. */
public final class DiceEngine {

    private DiceEngine() {
    }

    public enum DiceBet {
        SMALL, BIG, ODD, EVEN, ANY_TRIPLE,
        SINGLE_1, SINGLE_2, SINGLE_3, SINGLE_4, SINGLE_5, SINGLE_6,
        TRIPLE_1, TRIPLE_2, TRIPLE_3, TRIPLE_4, TRIPLE_5, TRIPLE_6,
        TOTAL_4, TOTAL_5, TOTAL_6, TOTAL_7, TOTAL_8, TOTAL_9, TOTAL_10,
        TOTAL_11, TOTAL_12, TOTAL_13, TOTAL_14, TOTAL_15, TOTAL_16, TOTAL_17
    }

    public record RollResult(int d1, int d2, int d3, int total, boolean triple, String size) {
    }

    public static RollResult roll(Random random) {
        return evaluateRoll(
                random.nextInt(6) + 1,
                random.nextInt(6) + 1,
                random.nextInt(6) + 1);
    }

    public static RollResult evaluateRoll(int d1, int d2, int d3) {
        int total = d1 + d2 + d3;
        boolean triple = (d1 == d2) && (d2 == d3);
        String size = triple ? "TRIPLE" : (total <= 10 ? "SMALL" : "BIG");
        return new RollResult(d1, d2, d3, total, triple, size);
    }

    /** Net chips won (positive) or lost (negative) for one bet on a dice roll. */
    public static long net(DiceBet bet, long amount, RollResult roll) {
        int total = roll.total();
        boolean triple = roll.triple();

        return switch (bet) {
            case SMALL -> (!triple && total >= 4 && total <= 10) ? amount : -amount;
            case BIG -> (!triple && total >= 11 && total <= 17) ? amount : -amount;
            case ODD -> (!triple && total % 2 == 1) ? amount : -amount;
            case EVEN -> (!triple && total % 2 == 0) ? amount : -amount;
            case ANY_TRIPLE -> triple ? amount * 30 : -amount;

            case SINGLE_1 -> singlePayout(1, amount, roll);
            case SINGLE_2 -> singlePayout(2, amount, roll);
            case SINGLE_3 -> singlePayout(3, amount, roll);
            case SINGLE_4 -> singlePayout(4, amount, roll);
            case SINGLE_5 -> singlePayout(5, amount, roll);
            case SINGLE_6 -> singlePayout(6, amount, roll);

            case TRIPLE_1 -> (triple && roll.d1() == 1) ? amount * 150 : -amount;
            case TRIPLE_2 -> (triple && roll.d1() == 2) ? amount * 150 : -amount;
            case TRIPLE_3 -> (triple && roll.d1() == 3) ? amount * 150 : -amount;
            case TRIPLE_4 -> (triple && roll.d1() == 4) ? amount * 150 : -amount;
            case TRIPLE_5 -> (triple && roll.d1() == 5) ? amount * 150 : -amount;
            case TRIPLE_6 -> (triple && roll.d1() == 6) ? amount * 150 : -amount;

            case TOTAL_4 -> total == 4 ? amount * 50 : -amount;
            case TOTAL_5 -> total == 5 ? amount * 30 : -amount;
            case TOTAL_6 -> total == 6 ? amount * 18 : -amount;
            case TOTAL_7 -> total == 7 ? amount * 12 : -amount;
            case TOTAL_8 -> total == 8 ? amount * 8 : -amount;
            case TOTAL_9 -> total == 9 ? amount * 6 : -amount;
            case TOTAL_10 -> total == 10 ? amount * 6 : -amount;
            case TOTAL_11 -> total == 11 ? amount * 6 : -amount;
            case TOTAL_12 -> total == 12 ? amount * 6 : -amount;
            case TOTAL_13 -> total == 13 ? amount * 8 : -amount;
            case TOTAL_14 -> total == 14 ? amount * 12 : -amount;
            case TOTAL_15 -> total == 15 ? amount * 18 : -amount;
            case TOTAL_16 -> total == 16 ? amount * 30 : -amount;
            case TOTAL_17 -> total == 17 ? amount * 50 : -amount;
        };
    }

    private static long singlePayout(int face, long amount, RollResult roll) {
        int matches = 0;
        if (roll.d1() == face) matches++;
        if (roll.d2() == face) matches++;
        if (roll.d3() == face) matches++;
        return matches > 0 ? amount * matches : -amount;
    }
}

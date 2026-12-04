package com.khmercardarena.khmercardarena.game;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.khmercardarena.khmercardarena.game.DiceEngine.DiceBet;
import com.khmercardarena.khmercardarena.game.DiceEngine.RollResult;

class DiceEngineTest {

    @Test
    void paysSmallBigOddEvenAndLosesOnTriple() {
        RollResult smallOdd = DiceEngine.evaluateRoll(1, 2, 4); // total 7
        assertEquals(100, DiceEngine.net(DiceBet.SMALL, 100, smallOdd));
        assertEquals(-100, DiceEngine.net(DiceBet.BIG, 100, smallOdd));
        assertEquals(100, DiceEngine.net(DiceBet.ODD, 100, smallOdd));
        assertEquals(-100, DiceEngine.net(DiceBet.EVEN, 100, smallOdd));

        RollResult bigEven = DiceEngine.evaluateRoll(4, 5, 5); // total 14
        assertEquals(100, DiceEngine.net(DiceBet.BIG, 100, bigEven));
        assertEquals(100, DiceEngine.net(DiceBet.EVEN, 100, bigEven));
        assertEquals(200, DiceEngine.net(DiceBet.SINGLE_5, 100, bigEven)); // two 5s

        // Triple loses Small/Big/Odd/Even, wins Any Triple & Specific Triple
        RollResult tripleSix = DiceEngine.evaluateRoll(6, 6, 6);
        assertEquals(-100, DiceEngine.net(DiceBet.BIG, 100, tripleSix));
        assertEquals(-100, DiceEngine.net(DiceBet.EVEN, 100, tripleSix));
        assertEquals(3000, DiceEngine.net(DiceBet.ANY_TRIPLE, 100, tripleSix));
        assertEquals(15000, DiceEngine.net(DiceBet.TRIPLE_6, 100, tripleSix));
        assertEquals(300, DiceEngine.net(DiceBet.SINGLE_6, 100, tripleSix));
    }

    @Test
    void paysExactTotals() {
        assertEquals(5000, DiceEngine.net(DiceBet.TOTAL_4, 100, DiceEngine.evaluateRoll(1, 1, 2)));
        assertEquals(600, DiceEngine.net(DiceBet.TOTAL_10, 100, DiceEngine.evaluateRoll(3, 3, 4)));
    }
}

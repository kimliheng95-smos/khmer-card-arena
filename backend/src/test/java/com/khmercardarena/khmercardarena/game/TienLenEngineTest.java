package com.khmercardarena.khmercardarena.game;

import static com.khmercardarena.khmercardarena.game.Card.Rank.*;
import static com.khmercardarena.khmercardarena.game.Card.Suit.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.khmercardarena.khmercardarena.game.TienLenEngine.Combo;
import com.khmercardarena.khmercardarena.game.TienLenEngine.ComboType;

class TienLenEngineTest {

    private static Card c(Card.Rank r, Card.Suit s) {
        return new Card(r, s);
    }

    @Test
    void classifiesValidCombosAndRejectsInvalid() {
        assertEquals(ComboType.SINGLE, TienLenEngine.evaluate(List.of(c(TWO, HEARTS))).type());
        assertEquals(ComboType.PAIR, TienLenEngine.evaluate(List.of(c(FIVE, SPADES), c(FIVE, HEARTS))).type());
        assertEquals(ComboType.TRIPLE, TienLenEngine.evaluate(List.of(c(SEVEN, SPADES), c(SEVEN, CLUBS), c(SEVEN, DIAMONDS))).type());
        assertEquals(ComboType.FOUR_OF_A_KIND, TienLenEngine.evaluate(List.of(c(NINE, SPADES), c(NINE, CLUBS), c(NINE, DIAMONDS), c(NINE, HEARTS))).type());
        assertEquals(ComboType.STRAIGHT, TienLenEngine.evaluate(List.of(c(THREE, SPADES), c(FOUR, HEARTS), c(FIVE, CLUBS))).type());
        assertEquals(ComboType.CONSECUTIVE_PAIRS, TienLenEngine.evaluate(List.of(
                c(THREE, SPADES), c(THREE, CLUBS),
                c(FOUR, DIAMONDS), c(FOUR, HEARTS),
                c(FIVE, SPADES), c(FIVE, CLUBS))).type());

        // Straights cannot contain 2
        assertThrows(IllegalArgumentException.class, () ->
                TienLenEngine.evaluate(List.of(c(ACE, SPADES), c(TWO, CLUBS), c(THREE, HEARTS))));
        // Different ranks cannot pair
        assertThrows(IllegalArgumentException.class, () ->
                TienLenEngine.evaluate(List.of(c(FOUR, SPADES), c(FIVE, SPADES))));
    }

    @Test
    void suitOrderAndBombRules() {
        // Suit order: ♠ < ♣ < ♦ < ♥
        Combo twoSpades = TienLenEngine.evaluate(List.of(c(TWO, SPADES)));
        Combo twoHearts = TienLenEngine.evaluate(List.of(c(TWO, HEARTS)));
        assertTrue(TienLenEngine.canBeat(twoHearts, twoSpades));
        assertFalse(TienLenEngine.canBeat(twoSpades, twoHearts));

        // 3 consecutive pairs beat a single 2
        Combo threePairs = TienLenEngine.evaluate(List.of(
                c(THREE, SPADES), c(THREE, CLUBS),
                c(FOUR, SPADES), c(FOUR, CLUBS),
                c(FIVE, SPADES), c(FIVE, CLUBS)));
        assertTrue(TienLenEngine.canBeat(threePairs, twoHearts));

        // Four of a kind beats a pair of 2s
        Combo pairTwos = TienLenEngine.evaluate(List.of(c(TWO, DIAMONDS), c(TWO, HEARTS)));
        Combo bomb = TienLenEngine.evaluate(List.of(c(SIX, SPADES), c(SIX, CLUBS), c(SIX, DIAMONDS), c(SIX, HEARTS)));
        assertFalse(TienLenEngine.canBeat(threePairs, pairTwos));
        assertTrue(TienLenEngine.canBeat(bomb, pairTwos));
    }

    @Test
    void choosesValidBotMove() {
        List<Card> hand = List.of(c(THREE, SPADES), c(SIX, CLUBS), c(ACE, DIAMONDS));
        Combo lead = TienLenEngine.chooseMove(hand, null);
        assertNotNull(lead);

        Combo response = TienLenEngine.chooseMove(hand, TienLenEngine.evaluate(List.of(c(KING, HEARTS))));
        assertNotNull(response);
        assertEquals(ACE, response.cards().get(0).rank());

        assertNull(TienLenEngine.chooseMove(hand, TienLenEngine.evaluate(List.of(c(TWO, SPADES)))));
    }
}

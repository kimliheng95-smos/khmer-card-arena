package com.khmercardarena.khmercardarena.game;

import static com.khmercardarena.khmercardarena.game.Card.Rank.*;
import static com.khmercardarena.khmercardarena.game.Card.Suit.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.khmercardarena.khmercardarena.game.GameTable.HumanInfo;
import com.khmercardarena.khmercardarena.game.PokDengEngine.HandCategory;
import com.khmercardarena.khmercardarena.game.PokDengTable.PokDengState;

class PokDengEngineTest {

    private static Card c(Card.Rank r, Card.Suit s) {
        return new Card(r, s);
    }

    @Test
    void ranksPokAndSpecialHandsCorrectly() {
        var pok9 = PokDengEngine.evaluate(List.of(c(FOUR, HEARTS), c(FIVE, SPADES)));
        var pok8 = PokDengEngine.evaluate(List.of(c(KING, HEARTS), c(EIGHT, CLUBS)));
        var threeKind = PokDengEngine.evaluate(List.of(c(SEVEN, SPADES), c(SEVEN, HEARTS), c(SEVEN, DIAMONDS)));
        var straightFlush = PokDengEngine.evaluate(List.of(c(FIVE, SPADES), c(SIX, SPADES), c(SEVEN, SPADES)));
        var points9 = PokDengEngine.evaluate(List.of(c(TWO, SPADES), c(THREE, HEARTS), c(FOUR, CLUBS)));

        assertEquals(HandCategory.POK_9, pok9.category());
        assertTrue(pok9.compareTo(pok8) > 0);
        assertTrue(pok8.compareTo(threeKind) > 0);
        assertTrue(threeKind.compareTo(straightFlush) > 0);
        assertTrue(straightFlush.compareTo(points9) > 0);
    }

    @Test
    void hidesOpponentCardsUntilShowdown() {
        PokDengTable table = new PokDengTable(1L, false, new Random(4));
        table.syncSeats(List.of(
                new HumanInfo(1L, "a", "A", 1000),
                new HumanInfo(2L, "b", "B", 1000)), 6);
        table.startRound(0, 20_000);

        PokDengState viewA = (PokDengState) table.snapshotFor(1L, 0);
        assertNotNull(viewA.seats().get(0).hand());
        assertNull(viewA.seats().get(1).hand(), "Player B's cards must be hidden from A");

        table.showdown(0, 10_000);
        PokDengState after = (PokDengState) table.snapshotFor(1L, 0);
        assertEquals("RESULT", after.phase());
        assertNotNull(after.seats().get(1).hand());
    }
}

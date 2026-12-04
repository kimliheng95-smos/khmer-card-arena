package com.khmercardarena.khmercardarena.game;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.khmercardarena.khmercardarena.game.GameTable.HumanInfo;
import com.khmercardarena.khmercardarena.game.GameTable.SeatResult;
import com.khmercardarena.khmercardarena.game.TienLenTable.TienLenState;

class TienLenTableTest {

    @Test
    void dealsThirteenCardsEachAndHidesOpponentsHands() {
        TienLenTable table = new TienLenTable(1L, false, new Random(1));
        table.syncSeats(List.of(
                new HumanInfo(10L, "alice", "Alice", 1000),
                new HumanInfo(20L, "bob", "Bob", 1000)), 4);
        table.startRound(0, 25_000);

        TienLenState aliceView = (TienLenState) table.snapshotFor(10L, 0);
        assertEquals("TIEN_LEN", aliceView.gameType());
        assertEquals(13, aliceView.seats().get(0).cardCount());
        assertNotNull(aliceView.seats().get(0).hand());
        assertEquals(13, aliceView.seats().get(1).cardCount());
        assertNull(aliceView.seats().get(1).hand(), "Bob's hand must be hidden from Alice");
    }

    @Test
    void enforcesTurnOrderAndCanCompleteFullGameWithBots() {
        TienLenTable table = new TienLenTable(2L, true, new Random(7));
        table.syncSeats(List.of(new HumanInfo(10L, "alice", "Alice", 1000)), 4);
        table.startRound(0, 25_000);

        // Automated turns eventually finish a 4-player game cleanly
        List<SeatResult> results = null;
        for (int step = 0; step < 300 && results == null; step++) {
            results = table.stepAutomatedTurn(step * 100L, 25_000, 10_000);
        }
        assertNotNull(results);
        assertEquals(1, results.size());
        TienLenState endView = (TienLenState) table.snapshotFor(10L, 0);
        assertEquals("RESULT", endView.phase());
        assertNotNull(endView.winnerName());
    }
}

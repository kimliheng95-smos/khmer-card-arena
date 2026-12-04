package com.khmercardarena.khmercardarena.game;

import java.util.List;

import com.khmercardarena.khmercardarena.game.GameTable.HumanInfo;

/** Common lifecycle contract for all in-memory multiplayer room tables. */
public interface RoomGame {

    Long roomId();

    GameType gameType();

    void syncSeats(List<HumanInfo> humans, int maxPlayers);

    void removeHuman(Long userId);

    int humanCount();

    void end(String reason);

    /** Returns the state object formatted for a specific viewer (or null for public broadcast). */
    Object snapshotFor(Long viewerUserId, long now);

    /** Whether each human needs a private personalized push over /topic/room/{id}/player/{userId}. */
    default boolean hasHiddenHands() {
        return false;
    }
}

package com.khmercardarena.khmercardarena.game;

/** Supported multiplayer games in Khmer Card Arena. */
public enum GameType {
    BACCARAT,
    POK_DENG,
    TIEN_LEN,
    DICE;

    public static GameType parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return BACCARAT;
        }
        try {
            return GameType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unsupported game type: " + raw);
        }
    }

    public int maxAllowedPlayers() {
        return this == TIEN_LEN ? 4 : 6;
    }
}

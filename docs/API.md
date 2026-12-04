# API Reference

Base URL: `http://localhost:8080`. Everything except `/api/auth/**`, `/api/health` and `/ws` needs
`Authorization: Bearer <JWT>`. Errors are uniform JSON: `{ "status": 400, "message": "Room is full" }`.

## Auth
| Method | Path | Body | Result |
|--------|------|------|--------|
| POST | `/api/auth/register` | `{ username, email, password (min 8), displayName }` | 201 `{ id, username, email, displayName, message }` |
| POST | `/api/auth/login` | `{ identifier (username or email), password }` | `{ id, username, email, displayName, token, tokenType, message }` |
| GET | `/api/health` | – | health check |

## Users
| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/users/me` | `{ id, username, email, displayName, createdAt, chips, roundsPlayed, roundsWon, roundsLost }` |
| PUT | `/api/users/me` | update `displayName` and `email` |
| GET | `/api/users` | all users |

## Rooms
| Method | Path | Body | Description |
|--------|------|------|-------------|
| POST | `/api/rooms/create` | `{ roomType: "PRIVATE" \| "PUBLIC", maxPlayers?: 2..6, gameType?: "BACCARAT" \| "POK_DENG" \| "TIEN_LEN" \| "DICE" }` | creates a room, caller becomes host |
| POST | `/api/rooms/join/private` | `{ roomCode }` | join by 6-character code |
| POST | `/api/rooms/join/public/{roomId}` | – | join a public room |
| GET | `/api/rooms/public` | – | public rooms (WAITING or PLAYING) that still have a free seat |
| GET | `/api/rooms/my` | – | active (non-FINISHED) rooms the current user is seated in |
| GET | `/api/rooms/{roomId}` | – | `{ roomId, roomCode, roomType, status, maxPlayers, currentPlayers, hostName }` |
| GET | `/api/rooms/{roomId}/players` | – | `[{ userId, username, displayName, isHost, joinedAt }]` |
| POST | `/api/rooms/{roomId}/leave` | – | leave; host passes to the longest-seated player; empty room → `FINISHED` |
| POST | `/api/rooms/{roomId}/chat` | `{ text }` | sends a live chat message (1–200 chars) to `/topic/room/{roomId}/chat` |

Room `status`: `WAITING` → `PLAYING` (game running) → back to `WAITING`; `FINISHED` when empty.

## Game (Baccarat)
| Method | Path | Body | Description |
|--------|------|------|-------------|
| POST | `/api/games/{roomId}/start` | `{ fillBots: boolean }` | host only; starts the round loop |
| POST | `/api/games/{roomId}/stop` | – | host only; ends the game, room → `WAITING` |
| POST | `/api/games/{roomId}/bet` | `{ betType: "PLAYER"\|"BANKER"\|"TIE", amount }` | adds chips to a spot (betting phase only); returns state |
| POST | `/api/games/{roomId}/clear-bets` | – | removes my bets for this round |
| POST | `/api/games/{roomId}/ready` | – | marks caller ready; if all humans are ready, deals immediately |
| POST | `/api/games/{roomId}/deal` | – | host only; deals immediately without waiting for the timer |
| POST | `/api/games/{roomId}/tienlen/play` | `{ cards: [{ rank, suit }] }` | Tien Len: play a combo on your turn |
| POST | `/api/games/{roomId}/tienlen/pass` | – | Tien Len: pass on the current trick |
| POST | `/api/games/{roomId}/pokdeng/hit` | – | Pok Deng: draw a 3rd card |
| POST | `/api/games/{roomId}/pokdeng/stand` | – | Pok Deng: stand with current cards |
| GET | `/api/games/{roomId}/state` | – | current table state tailored to caller |

### `GameState`
```json
{
  "roomId": 1,
  "phase": "BETTING | RESULT | ENDED | NOT_STARTED",
  "roundNumber": 3,
  "phaseEndsAt": 1767450000000,
  "resultMillis": 10000,
  "serverTime": 1767449990000,
  "minBet": 10, "maxBet": 5000, "shoeRemaining": 391,
  "seats": [{ "userId": 7, "username": "alice", "displayName": "Alice", "bot": false,
              "chips": 10095, "bets": { "BANKER": 100 }, "totalBet": 100, "lastNet": 95 }],
  "round": { "playerCards": [{ "rank": "K", "suit": "HEARTS", "value": 0 }], "bankerCards": [],
             "playerTotal": 7, "bankerTotal": 5, "outcome": "PLAYER | BANKER | TIE", "natural": false },
  "history": [{ "round": 2, "outcome": "BANKER", "playerTotal": 3, "bankerTotal": 8 }],
  "message": "Banker wins 8 to 3"
}
```
`round` is only present in `RESULT`/`ENDED`. Use `serverTime` to correct clock skew for countdowns.

## WebSocket (STOMP)
- Endpoint: `ws://localhost:8080/ws`. The STOMP `CONNECT` frame must carry `Authorization: Bearer <JWT>`.
- Subscriptions are allowed only for players currently in the room:
  - `/topic/room/{roomId}/game` → public table state (hidden hands masked)
  - `/topic/room/{roomId}/player/{userId}` → personalized state with caller's private hand (Tien Len / Pok Deng; subscribed only by `userId`)
  - `/topic/room/{roomId}/events` → `{ type: "PLAYERS_CHANGED" | "GAME_STARTED" | "GAME_STOPPED", status }`
  - `/topic/room/{roomId}/chat` → `{ userId, username, displayName, text, sentAt }`
- Clients send actions through the REST endpoints above.

## Configuration
`game.bet-millis` (default 20000) and `game.result-millis` (default 10000) in `application.properties`.

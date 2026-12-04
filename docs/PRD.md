# Khmer Card Arena — Product Requirements

## Vision
A real-time, multiplayer card & dice game arena for friends. Players sign up, create or join a
private room (by 6-character code) or public table (listed on the lobby while hosting), and
play together with virtual chips and optional bots.

## Games Supported
| Game | Players | Style |
|------|---------|-------|
| **Pok Deng PvP (ប៉ោកដេង)** | 2 – 6 | Direct PvP: each player holds private cards, chooses Hit/Stand, highest hand wins the pot |
| **Tien Len (ទៀនលេន)** | 2 – 4 | Direct PvP 13-card shedding game with pairs, straights, consecutive pairs, and bombs |
| **Khmer Dice / Sic Bo (ឡុកឡាក់)** | 2 – 6 | 3-dice prediction table (Small/Big, Odd/Even, Exact Totals, Singles, Triples) |
| **Baccarat (Punto Banco)** | 2 – 6 | Classic Player / Banker / Tie betting table with animated card reveal and bead plate |

## Core Features
- **Accounts & Stats**: Register, login, profile editing, `10,000` starting chips, `1,000` relief chips if below min bet, win/loss stats.
- **Rooms (2–6 seats)**: Private code & public table browser, live room roster, live room & table chat, automatic host reassignment on leave.
- **Real-Time Play**: Server-authoritative rules, STOMP over WebSocket, hidden private hands sent strictly per-user over `/topic/room/{id}/player/{userId}`.
- **Bots**: Optional bot fill for empty seats; bots leave cleanly when real friends join.

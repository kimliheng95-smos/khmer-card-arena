# Khmer Card Arena

Multiplayer card & dice arena for friends: private/public rooms (up to 6 players), live WebSocket play, bots to fill empty seats, live chat, and win/loss stats.

## Games Included
1. **Pok Deng PvP (ប៉ោកដេង — 2–6 players)**: Direct head-to-head PvP! Each player gets 2 private cards, chooses Hit or Stand, and the highest hand wins the pot.
2. **Tien Len (ទៀនលេន — 2–4 players)**: Classic 13-card direct PvP shedding game with pairs, straights, consecutive pairs, and 4-of-a-kind bombs.
3. **Khmer Dice / Sic Bo (ទាយគ្រាប់ឡុកឡាក់ — 2–6 players)**: 3-dice prediction table (Small/Big, Odd/Even, Exact Totals, Singles, Triples).
4. **Baccarat (Punto Banco — 2–6 players)**: Classic Player / Banker / Tie betting table with animated card reveal and bead plate.

- Rules: [docs/GAME-RULES.md](docs/GAME-RULES.md) · Requirements: [docs/PRD.md](docs/PRD.md)
- API: [docs/API.md](docs/API.md) · Database: [docs/ERD.md](docs/ERD.md)
- Free Cloud Deployment: [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md)

## Run it

### 1. Database
PostgreSQL on `localhost:5433` with a database named `khmer_card_arena` (credentials in
`backend/src/main/resources/application.properties`). Tables are created automatically.

### 2. Backend (`http://localhost:8080`)
```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

### 3. Frontend (`http://localhost:4200`)
```powershell
cd frontend\khmer-card-web
npm install
npm start                        # Local only: http://localhost:4200/login
npx ng serve --host 0.0.0.0      # Same Wi-Fi / LAN friends too
```

## Tests
```powershell
cd backend; .\mvnw.cmd test
cd frontend\khmer-card-web; npx ng test --watch=false
```

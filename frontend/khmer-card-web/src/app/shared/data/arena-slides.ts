import { GameType } from '../../core/services/game';

export interface ArenaSlide {
  id: number;
  gameType: GameType;
  themeName: string;
  color: string;
  accent: string;
  wordTop: string;
  wordBottom: string;
  titleLine1: string;
  titleLine2: string;
  spec: string;
  pills: [string, string];
  maxSeats: number;
  defaultSeats: number;
  stakeLabel: string;
  rulesSummary: string;
  altLabel: string;
}

export const ARENA_SLIDES: ArenaSlide[] = [
  {
    id: 0,
    gameType: 'POK_DENG',
    themeName: 'Ruby',
    color: '#C8577A',
    accent: '#FFD3DF',
    wordTop: 'KHMER',
    wordBottom: 'ARENA',
    titleLine1: 'Pok Deng /',
    titleLine2: 'PvP Stakes',
    spec: '3-Card PvP · Natural 9 · 2–6 Players',
    pills: ['2–6 Players', 'Direct PvP'],
    maxSeats: 6,
    defaultSeats: 2,
    stakeLabel: '10K Chips',
    rulesSummary:
      'Compare 2 or 3 cards head-to-head against fellow players. Natural 8 or 9 Pok stands automatically; flush, straight, or trips pay bonus multipliers.',
    altLabel: 'Pok Deng PvP table',
  },
  {
    id: 1,
    gameType: 'TIEN_LEN',
    themeName: 'Peach',
    color: '#E8A07A',
    accent: '#FFF4EA',
    wordTop: 'KHMER',
    wordBottom: 'ARENA',
    titleLine1: 'Tien Len /',
    titleLine2: '13 Cards',
    spec: '13-Card Shed · Bomb 2s · 2–4 Players',
    pills: ['2–4 Players', 'Turn Battle'],
    maxSeats: 4,
    defaultSeats: 2,
    stakeLabel: '10K Chips',
    rulesSummary:
      'Shed all 13 cards first using singles, pairs, sequences, or bomb combinations. Highest rank 2♠ (Pig) can be chopped by quads or pine bombs.',
    altLabel: 'Tien Len 13-card table',
  },
  {
    id: 2,
    gameType: 'DICE',
    themeName: 'Ube',
    color: '#9C84C8',
    accent: '#F3ECFF',
    wordTop: 'KHMER',
    wordBottom: 'ARENA',
    titleLine1: 'Khmer Dice /',
    titleLine2: 'Sic Bo Roll',
    spec: '3 Dice · Big / Small · Exact Totals',
    pills: ['2–6 Players', 'Live Roll'],
    maxSeats: 6,
    defaultSeats: 2,
    stakeLabel: '10K Chips',
    rulesSummary:
      'Predict Big (11–17), Small (4–10), Odd/Even, specific faces, or Any Triple before the shaker opens for instant chip payouts.',
    altLabel: 'Khmer 3-Dice table',
  },
  {
    id: 3,
    gameType: 'BACCARAT',
    themeName: 'Sage',
    color: '#5F9E8F',
    accent: '#E6FFF7',
    wordTop: 'KHMER',
    wordBottom: 'ARENA',
    titleLine1: 'Baccarat /',
    titleLine2: 'Punto Banco',
    spec: 'Player · Banker · Tie 8:1 · Live',
    pills: ['2–6 Players', 'Classic Table'],
    maxSeats: 6,
    defaultSeats: 2,
    stakeLabel: '10K Chips',
    rulesSummary:
      'Classic Punto Banco table for friends: back Player, Banker, or Tie (8:1) across crisp real-time WebSocket rounds.',
    altLabel: 'Baccarat table',
  },
];

export function getSlideByGame(gameType: GameType): ArenaSlide {
  return ARENA_SLIDES.find((s) => s.gameType === gameType) ?? ARENA_SLIDES[0];
}

import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Client } from '@stomp/stompjs';
import { Observable } from 'rxjs';
import { apiBaseUrl, wsBrokerUrl } from '../utils/api-url';

export type GameType = 'BACCARAT' | 'POK_DENG' | 'TIEN_LEN' | 'DICE';
export type BetType = 'PLAYER' | 'BANKER' | 'TIE';
export type GamePhase = 'NOT_STARTED' | 'BETTING' | 'ACTION' | 'PLAYING' | 'RESULT' | 'ENDED';
export type Suit = 'SPADES' | 'HEARTS' | 'DIAMONDS' | 'CLUBS';

export interface Card {
  rank: string;
  suit: Suit;
  value: number;
}

export interface RoundView {
  playerCards: Card[];
  bankerCards: Card[];
  playerTotal: number;
  bankerTotal: number;
  outcome: BetType;
  natural: boolean;
}

export interface Seat {
  userId: number | null;
  username: string;
  displayName: string;
  bot: boolean;
  chips: number;
  bets: Partial<Record<BetType, number>>;
  totalBet: number;
  lastNet: number;
  ready?: boolean;
}

export interface HistoryEntry {
  round: number;
  outcome: BetType;
  playerTotal: number;
  bankerTotal: number;
}

export interface GameState {
  roomId: number;
  gameType?: GameType;
  phase: GamePhase;
  roundNumber: number;
  phaseEndsAt: number;
  /** Length of the RESULT phase in ms (0 before the first round is dealt). */
  resultMillis: number;
  serverTime: number;
  minBet: number;
  maxBet: number;
  shoeRemaining: number;
  seats: Seat[];
  round: RoundView | null;
  history: HistoryEntry[];
  message: string;
}

export interface DiceRollResult {
  d1: number;
  d2: number;
  d3: number;
  total: number;
  triple: boolean;
  size: 'SMALL' | 'BIG' | 'TRIPLE';
}

export interface DiceSeat {
  userId: number | null;
  username: string;
  displayName: string;
  bot: boolean;
  chips: number;
  bets: Record<string, number>;
  totalBet: number;
  lastNet: number;
  ready: boolean;
}

export interface DiceHistoryEntry {
  round: number;
  d1: number;
  d2: number;
  d3: number;
  total: number;
  size: 'SMALL' | 'BIG' | 'TRIPLE';
}

export interface DiceState {
  roomId: number;
  gameType: 'DICE';
  phase: GamePhase;
  roundNumber: number;
  phaseEndsAt: number;
  resultMillis: number;
  serverTime: number;
  minBet: number;
  maxBet: number;
  roll: DiceRollResult | null;
  seats: DiceSeat[];
  history: DiceHistoryEntry[];
  message: string;
}

export interface TienLenSeat {
  userId: number | null;
  username: string;
  displayName: string;
  bot: boolean;
  chips: number;
  cardCount: number;
  hand: Card[] | null;
  passed: boolean;
  lastNet: number;
}

export interface TienLenState {
  roomId: number;
  gameType: 'TIEN_LEN';
  phase: GamePhase;
  roundNumber: number;
  phaseEndsAt: number;
  serverTime: number;
  currentTurnIndex: number;
  lastPlayedSeatIndex: number;
  lastComboType: string | null;
  tableCards: Card[];
  winnerName: string | null;
  pot: number;
  seats: TienLenSeat[];
  message: string;
}

export interface PokDengSeat {
  userId: number | null;
  username: string;
  displayName: string;
  bot: boolean;
  chips: number;
  cardCount: number;
  hand: Card[] | null;
  points: number;
  handLabel: string;
  stood: boolean;
  winner: boolean;
  lastNet: number;
}

export interface PokDengState {
  roomId: number;
  gameType: 'POK_DENG';
  phase: GamePhase;
  roundNumber: number;
  phaseEndsAt: number;
  serverTime: number;
  ante: number;
  pot: number;
  seats: PokDengSeat[];
  message: string;
}

export type AnyGameState = GameState | DiceState | TienLenState | PokDengState;

export interface RoomEvent {
  type: 'PLAYERS_CHANGED' | 'GAME_STARTED' | 'GAME_STOPPED';
  status: string;
}

export interface ChatMessage {
  userId: number;
  username: string;
  displayName: string;
  text: string;
  sentAt: number;
}

export interface RoomSocketHandlers<T = AnyGameState> {
  playerId?: number | null;
  onGame?: (state: T) => void;
  onEvent?: (event: RoomEvent) => void;
  onChat?: (message: ChatMessage) => void;
  onConnectionChange?: (connected: boolean) => void;
}

/** Duration of the RESULT phase on the server (used to pace the card reveal). */
export const RESULT_PHASE_MILLIS = 10_000;

@Injectable({
  providedIn: 'root',
})
export class GameService {
  private apiUrl = `${apiBaseUrl()}/games`;
  private wsUrl = wsBrokerUrl();

  constructor(private http: HttpClient) {}

  startGame(roomId: number, fillBots: boolean): Observable<AnyGameState> {
    return this.http.post<AnyGameState>(`${this.apiUrl}/${roomId}/start`, { fillBots });
  }

  stopGame(roomId: number): Observable<void> {
    return this.http.post<void>(`${this.apiUrl}/${roomId}/stop`, {});
  }

  placeBet(roomId: number, betType: string, amount: number): Observable<AnyGameState> {
    return this.http.post<AnyGameState>(`${this.apiUrl}/${roomId}/bet`, { betType, amount });
  }

  clearBets(roomId: number): Observable<AnyGameState> {
    return this.http.post<AnyGameState>(`${this.apiUrl}/${roomId}/clear-bets`, {});
  }

  markReady(roomId: number): Observable<AnyGameState> {
    return this.http.post<AnyGameState>(`${this.apiUrl}/${roomId}/ready`, {});
  }

  dealNow(roomId: number): Observable<AnyGameState> {
    return this.http.post<AnyGameState>(`${this.apiUrl}/${roomId}/deal`, {});
  }

  tienLenPlay(roomId: number, cards: { rank: string; suit: Suit }[]): Observable<TienLenState> {
    return this.http.post<TienLenState>(`${this.apiUrl}/${roomId}/tienlen/play`, { cards });
  }

  tienLenPass(roomId: number): Observable<TienLenState> {
    return this.http.post<TienLenState>(`${this.apiUrl}/${roomId}/tienlen/pass`, {});
  }

  pokDengHit(roomId: number): Observable<PokDengState> {
    return this.http.post<PokDengState>(`${this.apiUrl}/${roomId}/pokdeng/hit`, {});
  }

  pokDengStand(roomId: number): Observable<PokDengState> {
    return this.http.post<PokDengState>(`${this.apiUrl}/${roomId}/pokdeng/stand`, {});
  }

  getState(roomId: number): Observable<AnyGameState> {
    return this.http.get<AnyGameState>(`${this.apiUrl}/${roomId}/state`);
  }

  /**
   * Opens a STOMP connection and subscribes to the room's game, event, chat, and optional
   * private player hand topics. Returns a function that closes the connection.
   */
  connect<T = AnyGameState>(roomId: number, handlers: RoomSocketHandlers<T>): () => void {
    const token = localStorage.getItem('token') ?? '';

    const client = new Client({
      brokerURL: this.wsUrl,
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
    });

    client.onConnect = () => {
      client.subscribe(`/topic/room/${roomId}/game`, (message) =>
        handlers.onGame?.(JSON.parse(message.body) as T),
      );
      if (handlers.playerId) {
        client.subscribe(`/topic/room/${roomId}/player/${handlers.playerId}`, (message) =>
          handlers.onGame?.(JSON.parse(message.body) as T),
        );
      }
      client.subscribe(`/topic/room/${roomId}/events`, (message) =>
        handlers.onEvent?.(JSON.parse(message.body) as RoomEvent),
      );
      client.subscribe(`/topic/room/${roomId}/chat`, (message) =>
        handlers.onChat?.(JSON.parse(message.body) as ChatMessage),
      );
      handlers.onConnectionChange?.(true);
    };
    client.onWebSocketClose = () => handlers.onConnectionChange?.(false);
    client.onStompError = (frame) => console.error('STOMP error:', frame.headers['message']);

    client.activate();

    return () => {
      void client.deactivate();
    };
  }
}

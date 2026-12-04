import { Component, DestroyRef, afterNextRender, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import {
  Card,
  ChatMessage,
  GameService,
  Suit,
  TienLenSeat,
  TienLenState,
} from '../../../core/services/game';
import { Room, RoomPlayer, RoomService } from '../../../core/services/room';
import { User } from '../../../core/services/user';
import { extractErrorMessage } from '../../../core/utils/http-error';

export interface PlayedComboEntry {
  id: number;
  playerName: string;
  comboType: string | null;
  cards: Card[];
  tiltDeg: number;
}

const MAX_VISIBLE_PLAYS = 5;
const MAX_VISIBLE_TABLE_CARDS = 16;
const TILTS = [-3.5, 2.5, -2, 3.5, -1.5];

@Component({
  selector: 'app-tienlen-table',
  imports: [DecimalPipe, FormsModule],
  templateUrl: './tienlen-table.html',
  styleUrl: './tienlen-table.css',
})
export class TienLenTable {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private gameService = inject(GameService);
  private roomService = inject(RoomService);
  private userService = inject(User);
  private destroyRef = inject(DestroyRef);

  readonly quickReactions = ['🔥', '👏', '💣', '😎'];

  roomId = 0;

  readonly room = signal<Room | null>(null);
  readonly state = signal<TienLenState | null>(null);
  readonly players = signal<RoomPlayer[]>([]);
  readonly myUserId = signal<number | null>(null);
  readonly selectedKeys = signal<Set<string>>(new Set());
  readonly chatMessages = signal<ChatMessage[]>([]);
  readonly connected = signal(false);
  readonly busy = signal(false);
  readonly showRules = signal(false);
  readonly copiedCode = signal(false);
  readonly errorMessage = signal('');

  /** Keeps previously played combos visible in the current trick until table space fills up. */
  readonly playedPile = signal<PlayedComboEntry[]>([]);
  readonly isDealingCards = signal(false);

  chatDraft = '';

  private readonly now = signal(Date.now());
  private clockOffset = 0;
  private leavingOrRedirecting = false;
  private disconnectSocket: (() => void) | null = null;
  private dealTimer: ReturnType<typeof setTimeout> | null = null;
  private lastDealtRound = 0;
  private lastPlaySignature = '';
  private nextPlaySeq = 1;

  readonly phase = computed(() => this.state()?.phase ?? 'NOT_STARTED');
  readonly seats = computed(() => this.state()?.seats ?? []);

  readonly previousPlays = computed(() => {
    const pile = this.playedPile();
    return pile.length > 1 ? pile.slice(0, -1) : [];
  });

  readonly latestPlay = computed<PlayedComboEntry | null>(() => {
    const pile = this.playedPile();
    return pile.length > 0 ? pile[pile.length - 1] : null;
  });

  readonly mySeatIndex = computed(() => {
    const uid = this.myUserId();
    return this.seats().findIndex((s) => !s.bot && s.userId === uid);
  });

  readonly mySeat = computed<TienLenSeat | null>(() => {
    const idx = this.mySeatIndex();
    return idx >= 0 ? this.seats()[idx] : null;
  });

  readonly otherSeats = computed(() => {
    const idx = this.mySeatIndex();
    const list = this.seats();
    return list
      .map((seat, seatIndex) => ({ seat, seatIndex }))
      .filter((item) => item.seatIndex !== idx);
  });

  readonly isHost = computed(
    () => this.players().find((p) => p.userId === this.myUserId())?.isHost ?? false,
  );

  readonly isMyTurn = computed(
    () =>
      this.phase() === 'PLAYING' &&
      this.mySeatIndex() >= 0 &&
      this.state()?.currentTurnIndex === this.mySeatIndex(),
  );

  readonly canPass = computed(() => {
    const s = this.state();
    return (
      this.isMyTurn() &&
      !!s &&
      s.tableCards.length > 0 &&
      s.lastPlayedSeatIndex !== this.mySeatIndex()
    );
  });

  readonly secondsLeft = computed(() => {
    const s = this.state();
    if (!s) return 0;
    const serverNow = this.now() + this.clockOffset;
    return Math.max(0, Math.ceil((s.phaseEndsAt - serverNow) / 1000));
  });

  constructor() {
    afterNextRender(() => {
      this.roomId = Number(this.route.snapshot.paramMap.get('roomId'));

      this.userService.getCurrentUser().subscribe({
        next: (user) => {
          this.myUserId.set(user.id);
          this.connectSocket(user.id);
          this.loadState();
        },
        error: (error) =>
          this.errorMessage.set(extractErrorMessage(error, 'Unable to load your profile.')),
      });

      this.loadRoom();
      this.loadPlayers();

      const ticker = setInterval(() => this.now.set(Date.now()), 200);
      this.destroyRef.onDestroy(() => {
        this.disconnectSocket?.();
        clearInterval(ticker);
        if (this.dealTimer !== null) {
          clearTimeout(this.dealTimer);
          this.dealTimer = null;
        }
      });
    });
  }

  private connectSocket(playerId: number): void {
    if (this.disconnectSocket) return;
    this.disconnectSocket = this.gameService.connect<TienLenState>(this.roomId, {
      playerId,
      onGame: (state) => {
        const idx = state.seats?.findIndex((s) => !s.bot && s.userId === playerId) ?? -1;
        if (idx >= 0 && state.phase === 'PLAYING' && state.seats[idx].hand === null) {
          return;
        }
        this.applyState(state);
      },
      onEvent: (event) => {
        if (event.type === 'PLAYERS_CHANGED') {
          this.loadPlayers();
          this.loadRoom();
        }
        if (event.type === 'GAME_STOPPED') {
          this.backToRoom(this.state()?.message);
        }
      },
      onChat: (msg) => this.chatMessages.update((list) => [...list.slice(-39), msg]),
      onConnectionChange: (conn) => {
        this.connected.set(conn);
        if (conn) this.loadState();
      },
    });
  }

  private loadRoom(): void {
    this.roomService.getRoom(this.roomId).subscribe({
      next: (r) => this.room.set(r),
    });
  }

  private loadPlayers(): void {
    this.roomService.getRoomPlayers(this.roomId).subscribe({
      next: (p) => this.players.set(p),
    });
  }

  private loadState(): void {
    this.gameService.getState(this.roomId).subscribe({
      next: (s) => this.applyState(s as TienLenState),
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to load Tien Len.')),
    });
  }

  applyState(state: TienLenState): void {
    this.clockOffset = state.serverTime - Date.now();
    this.now.set(Date.now());
    this.state.set(state);

    if (state.roundNumber > 0 && state.roundNumber !== this.lastDealtRound) {
      this.lastDealtRound = state.roundNumber;
      this.playedPile.set([]);
      this.lastPlaySignature = '';
      if (state.phase === 'PLAYING') {
        this.triggerDealAnimation();
      }
    }

    this.syncPlayedPile(state);

    const myHand = this.mySeat()?.hand ?? [];
    const valid = new Set(myHand.map((c) => this.cardKey(c)));
    this.selectedKeys.update((prev) => {
      const next = new Set<string>();
      for (const k of prev) {
        if (valid.has(k)) next.add(k);
      }
      return next;
    });

    if (state.phase === 'ENDED' || state.phase === 'NOT_STARTED') {
      this.backToRoom(state.phase === 'ENDED' ? state.message : undefined);
    }
  }

  private triggerDealAnimation(): void {
    if (this.dealTimer !== null) {
      clearTimeout(this.dealTimer);
    }
    this.isDealingCards.set(true);
    this.dealTimer = setTimeout(() => {
      this.isDealingCards.set(false);
      this.dealTimer = null;
    }, 1050);
  }

  private syncPlayedPile(state: TienLenState): void {
    if (!state.tableCards || state.tableCards.length === 0) {
      if (state.phase === 'PLAYING') {
        this.playedPile.set([]);
        this.lastPlaySignature = '';
      }
      return;
    }

    const cardsSig = state.tableCards.map((c) => `${c.rank}-${c.suit}`).join(',');
    const sig = `${state.roundNumber}|${state.lastPlayedSeatIndex}|${state.lastComboType}|${cardsSig}`;
    if (sig === this.lastPlaySignature) {
      return;
    }
    this.lastPlaySignature = sig;

    const seq = this.nextPlaySeq++;
    const playerName =
      state.lastPlayedSeatIndex >= 0 && state.lastPlayedSeatIndex < state.seats.length
        ? state.seats[state.lastPlayedSeatIndex].displayName
        : 'Player';

    const entry: PlayedComboEntry = {
      id: seq,
      playerName,
      comboType: state.lastComboType,
      cards: state.tableCards,
      tiltDeg: TILTS[seq % TILTS.length],
    };

    this.playedPile.update((prev) => {
      const next = [...prev, entry];
      let totalCards = next.reduce((sum, item) => sum + item.cards.length, 0);
      // Only remove oldest plays when the felt runs out of room
      while (next.length > 1 && (next.length > MAX_VISIBLE_PLAYS || totalCards > MAX_VISIBLE_TABLE_CARDS)) {
        const dropped = next.shift();
        if (dropped) {
          totalCards -= dropped.cards.length;
        }
      }
      return next;
    });
  }

  private backToRoom(notice?: string): void {
    if (this.leavingOrRedirecting) return;
    this.leavingOrRedirecting = true;
    void this.router.navigate(['/room', this.roomId], {
      queryParams: notice ? { notice } : undefined,
    });
  }

  // ------------------------------------------------------------ actions

  cardKey(card: Card): string {
    return `${card.rank}-${card.suit}`;
  }

  isSelected(card: Card): boolean {
    return this.selectedKeys().has(this.cardKey(card));
  }

  toggleCard(card: Card): void {
    if (this.phase() !== 'PLAYING') return;
    const key = this.cardKey(card);
    this.selectedKeys.update((prev) => {
      const next = new Set(prev);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  }

  clearSelection(): void {
    this.selectedKeys.set(new Set());
  }

  playSelected(): void {
    if (!this.isMyTurn()) return;
    const hand = this.mySeat()?.hand ?? [];
    const selected = hand
      .filter((c) => this.selectedKeys().has(this.cardKey(c)))
      .map((c) => ({ rank: c.rank, suit: c.suit as Suit }));
    if (selected.length === 0) return;

    this.errorMessage.set('');
    this.gameService.tienLenPlay(this.roomId, selected).subscribe({
      next: (s) => {
        this.selectedKeys.set(new Set());
        this.applyState(s);
      },
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Invalid move.')),
    });
  }

  passTurn(): void {
    if (!this.canPass()) return;
    this.errorMessage.set('');
    this.gameService.tienLenPass(this.roomId).subscribe({
      next: (s) => {
        this.selectedKeys.set(new Set());
        this.applyState(s);
      },
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Cannot pass.')),
    });
  }

  toggleRules(): void {
    this.showRules.update((v) => !v);
  }

  copyRoomCode(): void {
    const code = this.room()?.roomCode;
    if (!code) return;
    navigator.clipboard?.writeText(code).then(() => {
      this.copiedCode.set(true);
      setTimeout(() => this.copiedCode.set(false), 1500);
    });
  }

  sendChat(text?: string): void {
    const content = (text ?? this.chatDraft).trim();
    if (!content) return;
    if (!text) this.chatDraft = '';
    this.roomService.sendChat(this.roomId, content).subscribe({
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to send message.')),
    });
  }

  stopGame(): void {
    this.busy.set(true);
    this.gameService.stopGame(this.roomId).subscribe({
      next: () => this.busy.set(false),
      error: (err) => {
        this.busy.set(false);
        this.errorMessage.set(extractErrorMessage(err, 'Unable to stop game.'));
      },
    });
  }

  leave(): void {
    this.leavingOrRedirecting = true;
    this.busy.set(true);
    this.roomService.leaveRoom(this.roomId).subscribe({
      next: () => void this.router.navigate(['/lobby']),
      error: (err) => {
        this.leavingOrRedirecting = false;
        this.busy.set(false);
        this.errorMessage.set(extractErrorMessage(err, 'Unable to leave room.'));
      },
    });
  }

  // ------------------------------------------------------------ view helpers

  suitSymbol(card: Card): string {
    switch (card.suit) {
      case 'SPADES':
        return '♠';
      case 'HEARTS':
        return '♥';
      case 'DIAMONDS':
        return '♦';
      default:
        return '♣';
    }
  }

  isRed(card: Card): boolean {
    return card.suit === 'HEARTS' || card.suit === 'DIAMONDS';
  }

  lastPlayedName(): string {
    const idx = this.state()?.lastPlayedSeatIndex ?? -1;
    return idx >= 0 && idx < this.seats().length ? this.seats()[idx].displayName : '';
  }

  currentTurnName(): string {
    const idx = this.state()?.currentTurnIndex ?? -1;
    return idx >= 0 && idx < this.seats().length ? this.seats()[idx].displayName : '';
  }
}

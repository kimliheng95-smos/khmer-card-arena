import {
  Component,
  DestroyRef,
  afterNextRender,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import {
  BetType,
  Card,
  ChatMessage,
  GameService,
  GameState,
  RESULT_PHASE_MILLIS,
  Seat,
} from '../../../core/services/game';
import { Room, RoomPlayer, RoomService } from '../../../core/services/room';
import { User } from '../../../core/services/user';
import { extractErrorMessage } from '../../../core/utils/http-error';

/** Time between each card flip during the reveal animation. */
const REVEAL_STEP_MILLIS = 900;

interface DealSlot {
  side: 'P' | 'B';
  index: number;
}

@Component({
  selector: 'app-game-table',
  imports: [DecimalPipe, FormsModule],
  templateUrl: './game-table.html',
  styleUrl: './game-table.css',
})
export class GameTable {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private gameService = inject(GameService);
  private roomService = inject(RoomService);
  private userService = inject(User);
  private destroyRef = inject(DestroyRef);

  readonly betTypes: BetType[] = ['PLAYER', 'TIE', 'BANKER'];
  readonly sides = ['P', 'B'] as const;
  readonly chipValues = [10, 50, 100, 500, 1000];
  readonly quickReactions = ['🔥', '👏', '🍀', '😎'];
  readonly betAreas: { type: BetType; label: string; payout: string }[] = [
    { type: 'PLAYER', label: 'PLAYER', payout: 'Pays 1 : 1' },
    { type: 'TIE', label: 'TIE', payout: 'Pays 8 : 1' },
    { type: 'BANKER', label: 'BANKER', payout: 'Pays 0.95 : 1' },
  ];

  roomId = 0;

  readonly room = signal<Room | null>(null);
  readonly state = signal<GameState | null>(null);
  readonly players = signal<RoomPlayer[]>([]);
  readonly myUserId = signal<number | null>(null);
  readonly chatMessages = signal<ChatMessage[]>([]);
  readonly selectedChip = signal(100);
  readonly connected = signal(false);
  readonly busy = signal(false);
  readonly showRules = signal(false);
  readonly soundEnabled = signal(true);
  readonly copiedCode = signal(false);
  readonly errorMessage = signal('');
  readonly lastBets = signal<Partial<Record<BetType, number>>>({});

  chatDraft = '';

  /** Local clock, ticking while the table is open, used for countdown and reveal. */
  private readonly now = signal(Date.now());
  /** serverTime - clientTime at the moment the last state arrived. */
  private clockOffset = 0;
  private leavingOrRedirecting = false;
  private lastPlayedRevealCount = 0;
  private lastWinRound = 0;
  private audioCtx: AudioContext | null = null;

  readonly phase = computed(() => this.state()?.phase ?? 'NOT_STARTED');
  readonly seats = computed(() => this.state()?.seats ?? []);
  readonly round = computed(() => this.state()?.round ?? null);
  readonly history = computed(() => this.state()?.history ?? []);

  readonly mySeat = computed<Seat | null>(
    () => this.seats().find((s) => !s.bot && s.userId === this.myUserId()) ?? null,
  );
  readonly isHost = computed(
    () => this.players().find((p) => p.userId === this.myUserId())?.isHost ?? false,
  );
  readonly humanSeatCount = computed(() => this.seats().filter((s) => !s.bot).length);

  /** Seconds left in the current phase. */
  readonly secondsLeft = computed(() => {
    const state = this.state();
    if (!state) {
      return 0;
    }
    const serverNow = this.now() + this.clockOffset;
    return Math.max(0, Math.ceil((state.phaseEndsAt - serverNow) / 1000));
  });

  readonly canBet = computed(() => this.phase() === 'BETTING' && this.mySeat() !== null);

  readonly hasLastBets = computed(() => {
    const prev = this.lastBets();
    return Object.values(prev).some((amount) => (amount ?? 0) > 0);
  });

  /** Order in which cards are flipped: P1, B1, P2, B2, then the third cards. */
  private readonly dealOrder = computed<DealSlot[]>(() => {
    const round = this.round();
    if (!round) {
      return [];
    }
    const order: DealSlot[] = [
      { side: 'P', index: 0 },
      { side: 'B', index: 0 },
      { side: 'P', index: 1 },
      { side: 'B', index: 1 },
    ];
    if (round.playerCards.length > 2) {
      order.push({ side: 'P', index: 2 });
    }
    if (round.bankerCards.length > 2) {
      order.push({ side: 'B', index: 2 });
    }
    return order;
  });

  /** How many cards have been flipped so far, derived from the server-synced clock. */
  readonly revealedCount = computed(() => {
    const state = this.state();
    if (!state || state.phase !== 'RESULT') {
      return 0;
    }
    const resultStart = state.phaseEndsAt - (state.resultMillis || RESULT_PHASE_MILLIS);
    const elapsed = this.now() + this.clockOffset - resultStart;
    // short pause before the first card flips
    return Math.max(0, Math.floor((elapsed - 500) / REVEAL_STEP_MILLIS) + 1);
  });

  readonly revealFinished = computed(() => {
    const round = this.round();
    return !!round && this.phase() === 'RESULT' && this.revealedCount() > this.dealOrder().length;
  });

  readonly playerTotalShown = computed(() => this.visibleTotal('P'));
  readonly bankerTotalShown = computed(() => this.visibleTotal('B'));

  readonly myNet = computed(() => (this.revealFinished() ? (this.mySeat()?.lastNet ?? 0) : 0));
  readonly myBetTotal = computed(() => this.mySeat()?.totalBet ?? 0);

  readonly historyCounts = computed(() => {
    const counts = { PLAYER: 0, BANKER: 0, TIE: 0 };
    for (const entry of this.history()) {
      counts[entry.outcome]++;
    }
    return counts;
  });

  /** Bead plate: six rows, filled column by column. */
  readonly beadPlate = computed(() => {
    const entries = this.history();
    const rows = 6;
    const columns = Math.max(12, Math.ceil(entries.length / rows));
    return Array.from({ length: columns * rows }, (_, i) => entries[i] ?? null);
  });

  constructor() {
    effect(() => {
      const count = this.revealedCount();
      const total = this.dealOrder().length;
      if (this.phase() === 'RESULT' && count > this.lastPlayedRevealCount && count <= total) {
        this.lastPlayedRevealCount = count;
        this.playTone(520, 0.05);
      } else if (this.phase() !== 'RESULT') {
        this.lastPlayedRevealCount = 0;
      }

      const roundNum = this.state()?.roundNumber ?? 0;
      if (this.revealFinished() && roundNum > this.lastWinRound && this.myNet() > 0) {
        this.lastWinRound = roundNum;
        this.playTone(660, 0.09);
        setTimeout(() => this.playTone(880, 0.14), 90);
      }
    });

    afterNextRender(() => {
      this.roomId = Number(this.route.snapshot.paramMap.get('roomId'));

      this.userService.getCurrentUser().subscribe({
        next: (user) => this.myUserId.set(user.id),
        error: (error) =>
          this.errorMessage.set(extractErrorMessage(error, 'Unable to load your profile.')),
      });

      this.loadRoom();
      this.loadPlayers();
      this.loadState();

      const disconnect = this.gameService.connect<GameState>(this.roomId, {
        onGame: (state) => this.applyState(state),
        onEvent: (event) => {
          if (event.type === 'PLAYERS_CHANGED') {
            this.loadPlayers();
            this.loadRoom();
          }
          if (event.type === 'GAME_STOPPED') {
            this.backToRoom(this.state()?.message);
          }
        },
        onChat: (msg) => {
          this.chatMessages.update((list) => [...list.slice(-39), msg]);
        },
        onConnectionChange: (connected) => {
          this.connected.set(connected);
          if (connected) {
            this.loadState(); // resync after (re)connect
          }
        },
      });

      const ticker = setInterval(() => this.now.set(Date.now()), 200);

      this.destroyRef.onDestroy(() => {
        disconnect();
        clearInterval(ticker);
      });
    });
  }

  // ------------------------------------------------------------ data

  private loadRoom(): void {
    this.roomService.getRoom(this.roomId).subscribe({
      next: (room) => this.room.set(room),
    });
  }

  private loadState(): void {
    this.gameService.getState(this.roomId).subscribe({
      next: (state) => this.applyState(state as GameState),
      error: (error) =>
        this.errorMessage.set(extractErrorMessage(error, 'Unable to load the game table.')),
    });
  }

  private loadPlayers(): void {
    this.roomService.getRoomPlayers(this.roomId).subscribe({
      next: (players) => this.players.set(players),
    });
  }

  private applyState(state: GameState): void {
    this.clockOffset = state.serverTime - Date.now();
    this.now.set(Date.now());
    this.state.set(state);

    // Remember the player's bets from a settled round so Rebet can replay them
    if (state.phase === 'RESULT') {
      const uid = this.myUserId();
      const seat = state.seats.find((s) => !s.bot && s.userId === uid);
      if (seat && seat.totalBet > 0) {
        this.lastBets.set({ ...seat.bets });
      }
    }

    if (state.phase === 'ENDED' || state.phase === 'NOT_STARTED') {
      this.backToRoom(state.phase === 'ENDED' ? state.message : undefined);
    }
  }

  private backToRoom(notice?: string): void {
    if (this.leavingOrRedirecting) {
      return;
    }
    this.leavingOrRedirecting = true;
    const queryParams = notice ? { notice } : undefined;
    void this.router.navigate(['/room', this.roomId], { queryParams });
  }

  // ------------------------------------------------------------ actions

  selectChip(value: number): void {
    this.selectedChip.set(value);
    this.playTone(420, 0.03);
  }

  toggleRules(): void {
    this.showRules.update((v) => !v);
  }

  toggleSound(): void {
    this.soundEnabled.update((v) => !v);
  }

  copyRoomCode(): void {
    const code = this.room()?.roomCode;
    if (!code) {
      return;
    }
    navigator.clipboard?.writeText(code).then(() => {
      this.copiedCode.set(true);
      setTimeout(() => this.copiedCode.set(false), 1500);
    });
  }

  bet(type: BetType): void {
    if (!this.canBet()) {
      return;
    }
    this.errorMessage.set('');
    this.playTone(340, 0.04);
    this.gameService.placeBet(this.roomId, type, this.selectedChip()).subscribe({
      next: (state) => this.applyState(state as GameState),
      error: (error) => this.showError(error, 'Unable to place bet.'),
    });
  }

  rebet(): void {
    if (!this.canBet() || this.myBetTotal() > 0 || !this.hasLastBets()) {
      return;
    }
    this.errorMessage.set('');
    this.playTone(380, 0.04);
    const entries = (Object.entries(this.lastBets()) as [BetType, number | undefined][]).filter(
      ([, amount]) => (amount ?? 0) > 0,
    );
    for (const [type, amount] of entries) {
      if (amount) {
        this.gameService.placeBet(this.roomId, type, amount).subscribe({
          next: (state) => this.applyState(state as GameState),
          error: (error) => this.showError(error, 'Unable to repeat bet.'),
        });
      }
    }
  }

  clearBets(): void {
    if (!this.canBet()) {
      return;
    }
    this.errorMessage.set('');
    this.gameService.clearBets(this.roomId).subscribe({
      next: (state) => this.applyState(state as GameState),
      error: (error) => this.showError(error, 'Unable to clear bets.'),
    });
  }

  ready(): void {
    if (!this.canBet()) {
      return;
    }
    this.errorMessage.set('');
    this.playTone(580, 0.05);
    this.gameService.markReady(this.roomId).subscribe({
      next: (state) => this.applyState(state as GameState),
      error: (error) => this.showError(error, 'Unable to mark ready.'),
    });
  }

  dealNow(): void {
    if (!this.canBet() || !this.isHost()) {
      return;
    }
    this.errorMessage.set('');
    this.gameService.dealNow(this.roomId).subscribe({
      next: (state) => this.applyState(state as GameState),
      error: (error) => this.showError(error, 'Unable to deal now.'),
    });
  }

  sendChat(text?: string): void {
    const content = (text ?? this.chatDraft).trim();
    if (!content) {
      return;
    }
    if (!text) {
      this.chatDraft = '';
    }
    this.roomService.sendChat(this.roomId, content).subscribe({
      error: (error) => this.showError(error, 'Unable to send message.'),
    });
  }

  stopGame(): void {
    this.busy.set(true);
    this.gameService.stopGame(this.roomId).subscribe({
      next: () => this.busy.set(false),
      error: (error) => {
        this.busy.set(false);
        this.showError(error, 'Unable to stop the game.');
      },
    });
  }

  leave(): void {
    this.leavingOrRedirecting = true;
    this.busy.set(true);
    this.roomService.leaveRoom(this.roomId).subscribe({
      next: () => void this.router.navigate(['/lobby']),
      error: (error) => {
        this.leavingOrRedirecting = false;
        this.busy.set(false);
        this.showError(error, 'Unable to leave the room.');
      },
    });
  }

  private showError(error: unknown, fallback: string): void {
    this.errorMessage.set(extractErrorMessage(error, fallback));
  }

  private playTone(freq: number, seconds: number): void {
    if (!this.soundEnabled() || typeof window === 'undefined') {
      return;
    }
    try {
      const Ctx =
        window.AudioContext ||
        (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
      if (!Ctx) {
        return;
      }
      this.audioCtx ??= new Ctx();
      const osc = this.audioCtx.createOscillator();
      const gain = this.audioCtx.createGain();
      osc.type = 'sine';
      osc.frequency.value = freq;
      gain.gain.setValueAtTime(0.05, this.audioCtx.currentTime);
      gain.gain.exponentialRampToValueAtTime(0.001, this.audioCtx.currentTime + seconds);
      osc.connect(gain);
      gain.connect(this.audioCtx.destination);
      osc.start();
      osc.stop(this.audioCtx.currentTime + seconds);
    } catch {
      // ignore audio context restrictions
    }
  }

  // ------------------------------------------------------------ view helpers

  myBet(type: BetType): number {
    return this.mySeat()?.bets[type] ?? 0;
  }

  tableBet(type: BetType): number {
    return this.seats().reduce((sum, seat) => sum + (seat.bets[type] ?? 0), 0);
  }

  cards(side: 'P' | 'B'): Card[] {
    const round = this.round();
    if (!round) {
      return [];
    }
    return side === 'P' ? round.playerCards : round.bankerCards;
  }

  isRevealed(side: 'P' | 'B', index: number): boolean {
    const position = this.dealOrder().findIndex((s) => s.side === side && s.index === index);
    return position >= 0 && position < this.revealedCount();
  }

  private visibleTotal(side: 'P' | 'B'): number {
    const round = this.round();
    if (!round) {
      return 0;
    }
    const cards = this.cards(side);
    let sum = 0;
    cards.forEach((card, index) => {
      if (this.isRevealed(side, index)) {
        sum += card.value;
      }
    });
    return sum % 10;
  }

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

  outcomeLabel(outcome: BetType | undefined): string {
    switch (outcome) {
      case 'PLAYER':
        return 'PLAYER WINS';
      case 'BANKER':
        return 'BANKER WINS';
      case 'TIE':
        return 'TIE';
      default:
        return '';
    }
  }

  beadClass(outcome: BetType | undefined): string {
    switch (outcome) {
      case 'PLAYER':
        return 'bead player';
      case 'BANKER':
        return 'bead banker';
      case 'TIE':
        return 'bead tie';
      default:
        return 'bead empty';
    }
  }

  beadLetter(outcome: BetType | undefined): string {
    return outcome === 'PLAYER' ? 'P' : outcome === 'BANKER' ? 'B' : outcome === 'TIE' ? 'T' : '';
  }

  initial(seat: Seat): string {
    return (seat.displayName || seat.username || '?').charAt(0).toUpperCase();
  }

  trackSeat(index: number, seat: Seat): string {
    return seat.userId ? 'u' + seat.userId : seat.username;
  }
}

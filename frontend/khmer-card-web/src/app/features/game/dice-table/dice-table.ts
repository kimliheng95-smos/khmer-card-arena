import { Component, DestroyRef, afterNextRender, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import {
  ChatMessage,
  DiceSeat,
  DiceState,
  GameService,
} from '../../../core/services/game';
import { Room, RoomPlayer, RoomService } from '../../../core/services/room';
import { User } from '../../../core/services/user';
import { extractErrorMessage } from '../../../core/utils/http-error';

interface DiceSpot {
  key: string;
  label: string;
  payout: string;
}

@Component({
  selector: 'app-dice-table',
  imports: [DecimalPipe, FormsModule],
  templateUrl: './dice-table.html',
  styleUrl: './dice-table.css',
})
export class DiceTable {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private gameService = inject(GameService);
  private roomService = inject(RoomService);
  private userService = inject(User);
  private destroyRef = inject(DestroyRef);

  readonly chipValues = [10, 50, 100, 500, 1000];
  readonly quickReactions = ['🔥', '🎲', '🍀', '😎'];

  readonly mainSpots: DiceSpot[] = [
    { key: 'SMALL', label: 'SMALL (តូច 4–10)', payout: '1 : 1' },
    { key: 'ANY_TRIPLE', label: 'ANY TRIPLE', payout: '30 : 1' },
    { key: 'BIG', label: 'BIG (ធំ 11–17)', payout: '1 : 1' },
  ];

  readonly paritySpots: DiceSpot[] = [
    { key: 'ODD', label: 'ODD (សេស)', payout: '1 : 1' },
    { key: 'EVEN', label: 'EVEN (គូ)', payout: '1 : 1' },
  ];

  readonly singleSpots: DiceSpot[] = [1, 2, 3, 4, 5, 6].map((n) => ({
    key: `SINGLE_${n}`,
    label: `🎲 ${n}`,
    payout: '1–3x',
  }));

  readonly totalSpots: DiceSpot[] = [
    { key: 'TOTAL_4', label: '4', payout: '50:1' },
    { key: 'TOTAL_5', label: '5', payout: '30:1' },
    { key: 'TOTAL_6', label: '6', payout: '18:1' },
    { key: 'TOTAL_7', label: '7', payout: '12:1' },
    { key: 'TOTAL_8', label: '8', payout: '8:1' },
    { key: 'TOTAL_9', label: '9', payout: '6:1' },
    { key: 'TOTAL_10', label: '10', payout: '6:1' },
    { key: 'TOTAL_11', label: '11', payout: '6:1' },
    { key: 'TOTAL_12', label: '12', payout: '6:1' },
    { key: 'TOTAL_13', label: '13', payout: '8:1' },
    { key: 'TOTAL_14', label: '14', payout: '12:1' },
    { key: 'TOTAL_15', label: '15', payout: '18:1' },
    { key: 'TOTAL_16', label: '16', payout: '30:1' },
    { key: 'TOTAL_17', label: '17', payout: '50:1' },
  ];

  readonly tripleSpots: DiceSpot[] = [1, 2, 3, 4, 5, 6].map((n) => ({
    key: `TRIPLE_${n}`,
    label: `${n}-${n}-${n}`,
    payout: '150:1',
  }));

  roomId = 0;

  readonly room = signal<Room | null>(null);
  readonly state = signal<DiceState | null>(null);
  readonly players = signal<RoomPlayer[]>([]);
  readonly myUserId = signal<number | null>(null);
  readonly chatMessages = signal<ChatMessage[]>([]);
  readonly selectedChip = signal(100);
  readonly connected = signal(false);
  readonly busy = signal(false);
  readonly showRules = signal(false);
  readonly copiedCode = signal(false);
  readonly errorMessage = signal('');
  readonly lastBets = signal<Record<string, number>>({});

  chatDraft = '';

  private readonly now = signal(Date.now());
  private clockOffset = 0;
  private leavingOrRedirecting = false;

  readonly phase = computed(() => this.state()?.phase ?? 'NOT_STARTED');
  readonly seats = computed(() => this.state()?.seats ?? []);
  readonly roll = computed(() => this.state()?.roll ?? null);
  readonly history = computed(() => this.state()?.history ?? []);

  readonly mySeat = computed<DiceSeat | null>(
    () => this.seats().find((s) => !s.bot && s.userId === this.myUserId()) ?? null,
  );

  readonly isHost = computed(
    () => this.players().find((p) => p.userId === this.myUserId())?.isHost ?? false,
  );

  readonly canBet = computed(() => this.phase() === 'BETTING' && this.mySeat() !== null);
  readonly myBetTotal = computed(() => this.mySeat()?.totalBet ?? 0);
  readonly hasLastBets = computed(() =>
    Object.values(this.lastBets()).some((amount) => amount > 0),
  );

  readonly secondsLeft = computed(() => {
    const s = this.state();
    if (!s) return 0;
    const serverNow = this.now() + this.clockOffset;
    return Math.max(0, Math.ceil((s.phaseEndsAt - serverNow) / 1000));
  });

  readonly diceList = computed(() => {
    const r = this.roll();
    return r ? [r.d1, r.d2, r.d3] : [];
  });

  constructor() {
    afterNextRender(() => {
      this.roomId = Number(this.route.snapshot.paramMap.get('roomId'));

      this.userService.getCurrentUser().subscribe({
        next: (user) => this.myUserId.set(user.id),
        error: (err) =>
          this.errorMessage.set(extractErrorMessage(err, 'Unable to load your profile.')),
      });

      this.loadRoom();
      this.loadPlayers();
      this.loadState();

      const disconnect = this.gameService.connect<DiceState>(this.roomId, {
        onGame: (s) => this.applyState(s),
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

      const ticker = setInterval(() => this.now.set(Date.now()), 200);
      this.destroyRef.onDestroy(() => {
        disconnect();
        clearInterval(ticker);
      });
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
      next: (s) => this.applyState(s as DiceState),
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to load Dice table.')),
    });
  }

  private applyState(state: DiceState): void {
    this.clockOffset = state.serverTime - Date.now();
    this.now.set(Date.now());
    this.state.set(state);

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
    if (this.leavingOrRedirecting) return;
    this.leavingOrRedirecting = true;
    void this.router.navigate(['/room', this.roomId], {
      queryParams: notice ? { notice } : undefined,
    });
  }

  // ------------------------------------------------------------ actions

  selectChip(value: number): void {
    this.selectedChip.set(value);
  }

  bet(key: string): void {
    if (!this.canBet()) return;
    this.errorMessage.set('');
    this.gameService.placeBet(this.roomId, key, this.selectedChip()).subscribe({
      next: (s) => this.applyState(s as DiceState),
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to place bet.')),
    });
  }

  rebet(): void {
    if (!this.canBet() || this.myBetTotal() > 0 || !this.hasLastBets()) return;
    this.errorMessage.set('');
    for (const [key, amount] of Object.entries(this.lastBets())) {
      if (amount > 0) {
        this.gameService.placeBet(this.roomId, key, amount).subscribe({
          next: (s) => this.applyState(s as DiceState),
          error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to repeat bet.')),
        });
      }
    }
  }

  clearBets(): void {
    if (!this.canBet()) return;
    this.errorMessage.set('');
    this.gameService.clearBets(this.roomId).subscribe({
      next: (s) => this.applyState(s as DiceState),
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to clear bets.')),
    });
  }

  ready(): void {
    if (!this.canBet()) return;
    this.errorMessage.set('');
    this.gameService.markReady(this.roomId).subscribe({
      next: (s) => this.applyState(s as DiceState),
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to mark ready.')),
    });
  }

  rollNow(): void {
    if (!this.canBet() || !this.isHost()) return;
    this.errorMessage.set('');
    this.gameService.dealNow(this.roomId).subscribe({
      next: (s) => this.applyState(s as DiceState),
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to roll dice.')),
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

  myBet(key: string): number {
    return this.mySeat()?.bets[key] ?? 0;
  }

  isWinner(key: string): boolean {
    const r = this.roll();
    if (!r || this.phase() !== 'RESULT') return false;
    if (key === 'SMALL') return !r.triple && r.total >= 4 && r.total <= 10;
    if (key === 'BIG') return !r.triple && r.total >= 11 && r.total <= 17;
    if (key === 'ODD') return !r.triple && r.total % 2 === 1;
    if (key === 'EVEN') return !r.triple && r.total % 2 === 0;
    if (key === 'ANY_TRIPLE') return r.triple;
    if (key.startsWith('SINGLE_')) {
      const f = Number(key.slice(7));
      return r.d1 === f || r.d2 === f || r.d3 === f;
    }
    if (key.startsWith('TRIPLE_')) {
      const f = Number(key.slice(7));
      return r.triple && r.d1 === f;
    }
    if (key.startsWith('TOTAL_')) {
      return r.total === Number(key.slice(6));
    }
    return false;
  }

  pipsFor(face: number): number[] {
    return Array.from({ length: face });
  }
}

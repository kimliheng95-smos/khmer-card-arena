import { Component, DestroyRef, afterNextRender, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import {
  Card,
  ChatMessage,
  GameService,
  PokDengSeat,
  PokDengState,
} from '../../../core/services/game';
import { Room, RoomPlayer, RoomService } from '../../../core/services/room';
import { User } from '../../../core/services/user';
import { extractErrorMessage } from '../../../core/utils/http-error';

@Component({
  selector: 'app-pokdeng-table',
  imports: [DecimalPipe, FormsModule],
  templateUrl: './pokdeng-table.html',
  styleUrl: './pokdeng-table.css',
})
export class PokDengTable {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private gameService = inject(GameService);
  private roomService = inject(RoomService);
  private userService = inject(User);
  private destroyRef = inject(DestroyRef);

  readonly quickReactions = ['🔥', '👏', '🍀', '😎'];

  roomId = 0;

  readonly room = signal<Room | null>(null);
  readonly state = signal<PokDengState | null>(null);
  readonly players = signal<RoomPlayer[]>([]);
  readonly myUserId = signal<number | null>(null);
  readonly chatMessages = signal<ChatMessage[]>([]);
  readonly connected = signal(false);
  readonly busy = signal(false);
  readonly showRules = signal(false);
  readonly copiedCode = signal(false);
  readonly errorMessage = signal('');

  chatDraft = '';

  private readonly now = signal(Date.now());
  private clockOffset = 0;
  private leavingOrRedirecting = false;
  private disconnectSocket: (() => void) | null = null;

  readonly phase = computed(() => this.state()?.phase ?? 'NOT_STARTED');
  readonly seats = computed(() => this.state()?.seats ?? []);

  readonly mySeat = computed<PokDengSeat | null>(
    () => this.seats().find((s) => !s.bot && s.userId === this.myUserId()) ?? null,
  );

  readonly isHost = computed(
    () => this.players().find((p) => p.userId === this.myUserId())?.isHost ?? false,
  );

  readonly canAct = computed(
    () => this.phase() === 'ACTION' && !!this.mySeat() && !this.mySeat()!.stood,
  );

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
        error: (err) =>
          this.errorMessage.set(extractErrorMessage(err, 'Unable to load your profile.')),
      });

      this.loadRoom();
      this.loadPlayers();

      const ticker = setInterval(() => this.now.set(Date.now()), 200);
      this.destroyRef.onDestroy(() => {
        this.disconnectSocket?.();
        clearInterval(ticker);
      });
    });
  }

  private connectSocket(playerId: number): void {
    if (this.disconnectSocket) return;
    this.disconnectSocket = this.gameService.connect<PokDengState>(this.roomId, {
      playerId,
      onGame: (state) => {
        const seat = state.seats?.find((s) => !s.bot && s.userId === playerId);
        if (seat && state.phase === 'ACTION' && seat.hand === null) {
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
      next: (s) => this.applyState(s as PokDengState),
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to load Pok Deng.')),
    });
  }

  private applyState(state: PokDengState): void {
    this.clockOffset = state.serverTime - Date.now();
    this.now.set(Date.now());
    this.state.set(state);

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

  hit(): void {
    if (!this.canAct()) return;
    this.errorMessage.set('');
    this.gameService.pokDengHit(this.roomId).subscribe({
      next: (s) => this.applyState(s),
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to draw card.')),
    });
  }

  stand(): void {
    if (!this.canAct()) return;
    this.errorMessage.set('');
    this.gameService.pokDengStand(this.roomId).subscribe({
      next: (s) => this.applyState(s),
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to stand.')),
    });
  }

  dealNow(): void {
    if (!this.isHost() || this.phase() !== 'ACTION') return;
    this.gameService.dealNow(this.roomId).subscribe({
      next: (s) => this.applyState(s as PokDengState),
      error: (err) => this.errorMessage.set(extractErrorMessage(err, 'Unable to showdown.')),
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

  cardBacks(count: number): number[] {
    return Array.from({ length: count });
  }
}

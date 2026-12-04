import { Component, DestroyRef, afterNextRender, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import { ChatMessage, GameService } from '../../../core/services/game';
import { Room, RoomPlayer, RoomService } from '../../../core/services/room';
import { User } from '../../../core/services/user';
import { extractErrorMessage } from '../../../core/utils/http-error';
import { BrandLogo } from '../../../shared/components/brand-logo/brand-logo';

@Component({
  selector: 'app-room-lobby',
  imports: [FormsModule, BrandLogo],
  templateUrl: './room-lobby.html',
  styleUrl: './room-lobby.css',
})
export class RoomLobby {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private roomService = inject(RoomService);
  private gameService = inject(GameService);
  private userService = inject(User);
  private destroyRef = inject(DestroyRef);

  roomId = 0;

  readonly room = signal<Room | null>(null);
  readonly players = signal<RoomPlayer[]>([]);
  readonly myUserId = signal<number | null>(null);
  readonly chatMessages = signal<ChatMessage[]>([]);

  readonly isLoading = signal(true);
  readonly isStarting = signal(false);
  readonly isJoining = signal(false);
  readonly isLeaving = signal(false);
  readonly fillBots = signal(true);
  readonly errorMessage = signal('');
  readonly noticeMessage = signal('');
  readonly copied = signal(false);
  readonly connected = signal(false);

  chatDraft = '';

  readonly isMember = computed(() => {
    const uid = this.myUserId();
    return uid !== null && this.players().some((p) => p.userId === uid);
  });

  readonly isHost = computed(() => {
    const uid = this.myUserId();
    return uid !== null && this.players().some((p) => p.userId === uid && p.isHost);
  });

  readonly emptySeats = computed(() => {
    const max = this.room()?.maxPlayers ?? 0;
    return Array.from({ length: Math.max(0, max - this.players().length) });
  });

  private disconnectSocket: (() => void) | null = null;

  constructor() {
    afterNextRender(() => {
      this.roomId = Number(this.route.snapshot.paramMap.get('roomId'));
      const notice = this.route.snapshot.queryParamMap.get('notice');
      if (notice) {
        this.noticeMessage.set(notice);
      }

      this.userService.getCurrentUser().subscribe({
        next: (user) => {
          this.myUserId.set(user.id);
          this.checkStateAfterLoad();
        },
        error: (error) =>
          this.errorMessage.set(extractErrorMessage(error, 'Unable to load your profile.')),
      });

      this.loadRoom();

      this.destroyRef.onDestroy(() => {
        this.disconnectSocket?.();
      });
    });
  }

  private checkStateAfterLoad(): void {
    const r = this.room();
    if (!r) {
      return;
    }
    if (r.status === 'PLAYING' && this.isMember()) {
      this.openTable();
      return;
    }
    this.maybeConnectSocket();
  }

  private maybeConnectSocket(): void {
    const r = this.room();
    if (!r || r.status === 'FINISHED' || !this.isMember() || this.disconnectSocket) {
      return;
    }

    this.disconnectSocket = this.gameService.connect(this.roomId, {
      onEvent: (event) => {
        if (event.type === 'GAME_STARTED') {
          this.openTable();
        } else {
          this.loadRoom();
        }
      },
      onChat: (msg) => {
        this.chatMessages.update((list) => [...list.slice(-39), msg]);
      },
      onConnectionChange: (conn) => {
        this.connected.set(conn);
        if (conn) {
          this.loadRoom();
        }
      },
    });
  }

  loadRoom(): void {
    this.roomService.getRoom(this.roomId).subscribe({
      next: (response) => {
        this.room.set(response);
        this.isLoading.set(false);
        this.loadPlayers();
      },
      error: (error) => {
        this.isLoading.set(false);
        this.errorMessage.set(extractErrorMessage(error, 'Unable to load room details.'));
      },
    });
  }

  loadPlayers(): void {
    this.roomService.getRoomPlayers(this.roomId).subscribe({
      next: (response) => {
        this.players.set(response);
        this.checkStateAfterLoad();
      },
      error: (error) => console.error('Players Error:', error),
    });
  }

  sendChat(): void {
    const text = this.chatDraft.trim();
    if (!text || !this.isMember()) {
      return;
    }
    this.chatDraft = '';
    this.roomService.sendChat(this.roomId, text).subscribe({
      error: (error) =>
        this.errorMessage.set(extractErrorMessage(error, 'Unable to send message.')),
    });
  }

  joinThisPublicRoom(): void {
    this.errorMessage.set('');
    this.isJoining.set(true);

    this.roomService.joinPublicRoom(this.roomId).subscribe({
      next: () => {
        this.isJoining.set(false);
        this.loadRoom();
      },
      error: (error) => {
        this.isJoining.set(false);
        this.errorMessage.set(extractErrorMessage(error, 'Unable to join room.'));
      },
    });
  }

  startGame(): void {
    this.errorMessage.set('');
    this.isStarting.set(true);

    this.gameService.startGame(this.roomId, this.fillBots()).subscribe({
      next: () => this.openTable(),
      error: (error) => {
        this.isStarting.set(false);
        this.errorMessage.set(extractErrorMessage(error, 'Unable to start the game.'));
      },
    });
  }

  toggleBots(event: Event): void {
    this.fillBots.set((event.target as HTMLInputElement).checked);
  }

  openTable(): void {
    void this.router.navigate(['/game', this.roomId]);
  }

  backToLobby(): void {
    void this.router.navigate(['/lobby']);
  }

  leaveRoom(): void {
    this.isLeaving.set(true);

    this.roomService.leaveRoom(this.roomId).subscribe({
      next: () => {
        this.disconnectSocket?.();
        void this.router.navigate(['/lobby']);
      },
      error: (error) => {
        this.isLeaving.set(false);
        this.errorMessage.set(extractErrorMessage(error, 'Unable to leave the room.'));
      },
    });
  }

  gameLabel(): string {
    switch (this.room()?.gameType) {
      case 'POK_DENG':
        return 'Pok Deng PvP';
      case 'TIEN_LEN':
        return 'Tien Len';
      case 'DICE':
        return 'Khmer Dice';
      default:
        return 'Baccarat';
    }
  }

  copyCode(): void {
    const code = this.room()?.roomCode;
    if (!code) {
      return;
    }
    navigator.clipboard?.writeText(code).then(() => {
      this.copied.set(true);
      setTimeout(() => this.copied.set(false), 1500);
    });
  }
}

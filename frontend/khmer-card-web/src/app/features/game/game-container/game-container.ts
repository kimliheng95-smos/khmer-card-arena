import { Component, afterNextRender, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';

import { GameType } from '../../../core/services/game';
import { RoomService } from '../../../core/services/room';
import { extractErrorMessage } from '../../../core/utils/http-error';
import { DiceTable } from '../dice-table/dice-table';
import { GameTable } from '../game-table/game-table';
import { PokDengTable } from '../pokdeng-table/pokdeng-table';
import { TienLenTable } from '../tienlen-table/tienlen-table';

@Component({
  selector: 'app-game-container',
  imports: [GameTable, DiceTable, TienLenTable, PokDengTable],
  template: `
    @if (errorMessage()) {
      <div class="flex min-h-screen flex-col items-center justify-center bg-[#101014] p-6 text-white">
        <p class="mb-4 rounded-xl border border-red-500/30 bg-red-500/10 p-4 text-red-400">
          {{ errorMessage() }}
        </p>
        <button
          (click)="back()"
          class="rounded-xl border border-white/10 px-4 py-2 text-sm hover:bg-white/5"
        >
          Back to Lobby
        </button>
      </div>
    } @else {
      @switch (gameType()) {
        @case ('BACCARAT') {
          <app-game-table />
        }
        @case ('DICE') {
          <app-dice-table />
        }
        @case ('TIEN_LEN') {
          <app-tienlen-table />
        }
        @case ('POK_DENG') {
          <app-pokdeng-table />
        }
        @default {
          <div class="flex min-h-screen items-center justify-center bg-[#101014] text-gray-400">
            Loading game table…
          </div>
        }
      }
    }
  `,
})
export class GameContainer {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private roomService = inject(RoomService);

  readonly gameType = signal<GameType | null>(null);
  readonly errorMessage = signal('');

  constructor() {
    afterNextRender(() => {
      const roomId = Number(this.route.snapshot.paramMap.get('roomId'));
      this.roomService.getRoom(roomId).subscribe({
        next: (room) => this.gameType.set(room.gameType || 'BACCARAT'),
        error: (error) =>
          this.errorMessage.set(extractErrorMessage(error, 'Unable to load room.')),
      });
    });
  }

  back(): void {
    void this.router.navigate(['/lobby']);
  }
}

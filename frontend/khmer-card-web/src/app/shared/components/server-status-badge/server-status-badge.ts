import { Component, inject } from '@angular/core';

import { BackendWarmupService } from '../../../core/services/backend-warmup';

@Component({
  selector: 'app-server-status-badge',
  standalone: true,
  template: `
    @if (warmup.statusText()) {
      <span
        class="liquid-glass inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-[11px] font-medium text-white/80"
      >
        <span
          class="h-1.5 w-1.5 rounded-full"
          [class]="
            warmup.status() === 'ready'
              ? 'bg-emerald-400'
              : warmup.status() === 'offline'
                ? 'bg-rose-400'
                : 'bg-amber-300 animate-pulse'
          "
        ></span>
        <span>{{ warmup.statusText() }}</span>
      </span>
    }
  `,
})
export class ServerStatusBadge {
  readonly warmup = inject(BackendWarmupService);
}

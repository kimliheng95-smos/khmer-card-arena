import { isPlatformBrowser } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Injectable, PLATFORM_ID, computed, inject, signal } from '@angular/core';
import { Observable, finalize, timeout } from 'rxjs';

import { apiBaseUrl, isMissingCloudBackendConfig } from '../utils/api-url';

export type WarmupStatus = 'idle' | 'waking' | 'ready' | 'offline';

const WARM_TTL_MS = 240_000;
const AUTH_REQUEST_TIMEOUT_MS = 70_000;
const AUTH_SLOW_NOTICE_MS = 3_500;

/**
 * Wraps an auth HTTP Observable with a slow-wake callback and hard timeout so
 * free-tier cold starts never leave the submit button stuck indefinitely.
 */
export function withAuthTimeout<T>(
  source$: Observable<T>,
  onSlow: () => void,
  onDone: () => void,
): Observable<T> {
  const slowTimer = setTimeout(onSlow, AUTH_SLOW_NOTICE_MS);
  return source$.pipe(
    timeout(AUTH_REQUEST_TIMEOUT_MS),
    finalize(() => {
      clearTimeout(slowTimer);
      onDone();
    }),
  );
}

/**
 * Pre-warms the cloud backend and database in the background so login and registration
 * respond quickly even after Render/Neon free-tier auto-sleep.
 */
@Injectable({
  providedIn: 'root',
})
export class BackendWarmupService {
  private http = inject(HttpClient, { optional: true });
  private platformId = inject(PLATFORM_ID);

  readonly status = signal<WarmupStatus>('idle');
  readonly statusText = computed(() => {
    switch (this.status()) {
      case 'waking':
        return 'កំពុងដាស់ Cloud Server... (អាចចាំ ~30–50s)';
      case 'ready':
        return 'Server Ready';
      case 'offline':
        return 'Server មិនទាន់ឆ្លើយតប · សាកម្តងទៀត';
      default:
        return '';
    }
  });

  private inFlight = false;
  private lastReadyAt = 0;

  warmUp(): void {
    if (!isPlatformBrowser(this.platformId) || !this.http || isMissingCloudBackendConfig()) {
      return;
    }
    if (this.inFlight) {
      return;
    }
    if (this.status() === 'ready' && Date.now() - this.lastReadyAt < WARM_TTL_MS) {
      return;
    }

    this.inFlight = true;
    if (this.status() !== 'ready') {
      this.status.set('waking');
    }

    this.http
      .get(`${apiBaseUrl()}/health?db=true`, { responseType: 'text' })
      .pipe(
        timeout(65_000),
        finalize(() => {
          this.inFlight = false;
        }),
      )
      .subscribe({
        next: () => {
          this.lastReadyAt = Date.now();
          this.status.set('ready');
        },
        error: () => {
          this.status.set('offline');
        },
      });
  }

  markReady(): void {
    this.lastReadyAt = Date.now();
    this.status.set('ready');
  }
}

import { Component, afterNextRender, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { Auth } from '../../../core/services/auth';
import { BackendWarmupService, withAuthTimeout } from '../../../core/services/backend-warmup';
import { GameType } from '../../../core/services/game';
import { SiteNavigationService } from '../../../core/services/site-navigation';
import { isMissingCloudBackendConfig } from '../../../core/utils/api-url';
import { extractErrorMessage } from '../../../core/utils/http-error';
import { ServerStatusBadge } from '../../../shared/components/server-status-badge/server-status-badge';
import { ARENA_SLIDES, getSlideByGame } from '../../../shared/data/arena-slides';

@Component({
  imports: [RouterLink, FormsModule, ServerStatusBadge],
  selector: 'app-login',
  styleUrl: './login.css',
  templateUrl: './login.html',
})
export class Login {
  private auth = inject(Auth);
  private router = inject(Router);
  private route = inject(ActivatedRoute, { optional: true });
  private siteNav = inject(SiteNavigationService);
  readonly warmup = inject(BackendWarmupService);

  readonly slides = ARENA_SLIDES;
  readonly selectedGame = signal<GameType>('POK_DENG');
  readonly selectedSeats = signal<number | null>(null);
  readonly activeSlide = computed(() => getSlideByGame(this.selectedGame()));

  identifier = '';
  password = '';

  readonly errorMessage = signal('');
  readonly isLoading = signal(false);
  readonly isSlowWake = signal(false);
  readonly missingCloudBackend = signal(isMissingCloudBackendConfig());

  constructor() {
    const qp = this.route?.snapshot?.queryParamMap;
    const gameParam = qp?.get('game') as GameType | null;
    const seatsParam = qp?.get('seats');
    if (gameParam && ARENA_SLIDES.some((s) => s.gameType === gameParam)) {
      this.selectedGame.set(gameParam);
    }
    if (seatsParam) {
      const parsed = Number(seatsParam);
      if (!Number.isNaN(parsed) && parsed >= 2 && parsed <= 6) {
        this.selectedSeats.set(parsed);
      }
    }

    afterNextRender(() => {
      if (localStorage.getItem('token')) {
        void this.navigateAfterAuth();
        return;
      }
      this.warmup.warmUp();
    });
  }

  queryCarryOver(): Record<string, string | number> {
    const params: Record<string, string | number> = { game: this.selectedGame() };
    const seats = this.selectedSeats();
    if (seats !== null) {
      params['seats'] = seats;
    }
    return params;
  }

  private navigateAfterAuth(): Promise<boolean> {
    return this.router.navigate(['/lobby'], {
      queryParams: this.queryCarryOver(),
    });
  }

  onLogin(): void {
    this.errorMessage.set('');

    if (!this.identifier.trim() || !this.password) {
      this.errorMessage.set('Please enter your username/email and password.');
      return;
    }

    this.isLoading.set(true);
    this.isSlowWake.set(false);

    withAuthTimeout(
      this.auth.login({
        identifier: this.identifier.trim(),
        password: this.password,
      }),
      () => this.isSlowWake.set(true),
      () => {
        this.isLoading.set(false);
        this.isSlowWake.set(false);
      },
    ).subscribe({
      next: (response) => {
        this.warmup.markReady();
        localStorage.setItem('token', response.token);
        this.siteNav.refreshAuthState();
        void this.navigateAfterAuth();
      },
      error: (error) => {
        this.errorMessage.set(extractErrorMessage(error, 'Login failed! Please try again.'));
      },
    });
  }
}

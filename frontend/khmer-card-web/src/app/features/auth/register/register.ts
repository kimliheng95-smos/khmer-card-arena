import { Component, afterNextRender, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { Auth } from '../../../core/services/auth';
import { BackendWarmupService, withAuthTimeout } from '../../../core/services/backend-warmup';
import { GameType } from '../../../core/services/game';
import { extractErrorMessage } from '../../../core/utils/http-error';
import { ServerStatusBadge } from '../../../shared/components/server-status-badge/server-status-badge';
import { ARENA_SLIDES, getSlideByGame } from '../../../shared/data/arena-slides';

@Component({
  imports: [RouterLink, FormsModule, ServerStatusBadge],
  selector: 'app-register',
  styleUrl: './register.css',
  templateUrl: './register.html',
})
export class Register {
  private auth = inject(Auth);
  private router = inject(Router);
  private route = inject(ActivatedRoute, { optional: true });
  readonly warmup = inject(BackendWarmupService);

  readonly slides = ARENA_SLIDES;
  readonly selectedGame = signal<GameType>('TIEN_LEN');
  readonly selectedSeats = signal<number | null>(null);
  readonly activeSlide = computed(() => getSlideByGame(this.selectedGame()));

  username = '';
  displayName = '';
  email = '';
  password = '';
  confirmPassword = '';

  readonly errorMessage = signal('');
  readonly successMessage = signal('');
  readonly isLoading = signal(false);
  readonly isSlowWake = signal(false);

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

  register(): void {
    this.errorMessage.set('');
    this.successMessage.set('');

    if (!this.username.trim() || !this.email.trim() || !this.password || !this.confirmPassword) {
      this.errorMessage.set('Please fill in all fields.');
      return;
    }

    if (this.username.trim().length < 3) {
      this.errorMessage.set('Username must be at least 3 characters.');
      return;
    }

    if (this.password !== this.confirmPassword) {
      this.errorMessage.set('Passwords do not match.');
      return;
    }

    if (this.password.length < 8) {
      this.errorMessage.set('Password must be at least 8 characters.');
      return;
    }

    this.isLoading.set(true);
    this.isSlowWake.set(false);

    const name = this.displayName.trim() || this.username.trim();

    withAuthTimeout(
      this.auth.register({
        username: this.username.trim(),
        email: this.email.trim(),
        password: this.password,
        displayName: name,
      }),
      () => this.isSlowWake.set(true),
      () => {
        this.isLoading.set(false);
        this.isSlowWake.set(false);
      },
    ).subscribe({
      next: (response) => {
        this.warmup.markReady();
        this.successMessage.set(response.message);
        void this.router.navigate(['/login'], { queryParams: this.queryCarryOver() });
      },
      error: (error) => {
        this.errorMessage.set(
          extractErrorMessage(error, 'Registration failed. Please try again.'),
        );
      },
    });
  }
}

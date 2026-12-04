import { Component, DestroyRef, afterNextRender, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';

import { BrandLogo } from '../../../shared/components/brand-logo/brand-logo';
import { HeroCards } from '../../../shared/components/hero-cards/hero-cards';
import { ARENA_SLIDES, ArenaSlide } from '../../../shared/data/arena-slides';

@Component({
  selector: 'app-home-hero',
  standalone: true,
  imports: [BrandLogo, HeroCards],
  templateUrl: './home-hero.html',
  styleUrl: './home-hero.css',
})
export class HomeHero {
  private router = inject(Router);
  private destroyRef = inject(DestroyRef);

  readonly slides: ArenaSlide[] = ARENA_SLIDES;
  readonly currentIndex = signal(0);
  readonly seats = signal(2);
  readonly activeNav = signal<'Home' | 'Games'>('Home');
  readonly menuOpen = signal(false);
  readonly gamesMenuOpen = signal(false);
  readonly showRules = signal(false);
  readonly isLoggedIn = signal(false);

  readonly currentSlide = computed(() => this.slides[this.currentIndex()]);

  private rotateTimer: ReturnType<typeof setInterval> | null = null;

  constructor() {
    afterNextRender(() => {
      this.isLoggedIn.set(Boolean(localStorage.getItem('token')));
      this.startAutoRotate();

      this.destroyRef.onDestroy(() => {
        if (this.rotateTimer !== null) {
          clearInterval(this.rotateTimer);
          this.rotateTimer = null;
        }
      });
    });
  }

  private startAutoRotate(): void {
    if (typeof window !== 'undefined' && typeof window.matchMedia === 'function') {
      if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
        return;
      }
    }
    this.rotateTimer = setInterval(() => {
      if (!this.showRules() && !this.gamesMenuOpen() && typeof document !== 'undefined' && !document.hidden) {
        this.go(1);
      }
    }, 4500);
  }

  selectNav(tab: 'Home' | 'Games'): void {
    this.activeNav.set(tab);
    this.gamesMenuOpen.set(false);
  }

  toggleMenu(): void {
    this.menuOpen.update((v) => !v);
  }

  toggleGamesDropdown(): void {
    this.gamesMenuOpen.update((v) => !v);
  }

  jumpTo(idx: number): void {
    const slide = this.slides[idx];
    if (!slide) {
      return;
    }
    this.currentIndex.set(idx);
    this.activeNav.set('Games');
    if (this.seats() > slide.maxSeats) {
      this.seats.set(slide.maxSeats);
    }
  }

  go(dir: 1 | -1): void {
    const n = this.slides.length;
    const nextIdx = (this.currentIndex() + dir + n) % n;
    this.jumpTo(nextIdx);
  }

  adjustSeats(delta: number): void {
    const maxSeats = this.currentSlide().maxSeats;
    const next = Math.min(maxSeats, Math.max(2, this.seats() + delta));
    this.seats.set(next);
  }

  openRules(): void {
    this.gamesMenuOpen.set(false);
    this.showRules.set(true);
  }

  closeRules(): void {
    this.showRules.set(false);
  }

  goToAccount(): void {
    this.menuOpen.set(false);
    if (typeof localStorage !== 'undefined' && localStorage.getItem('token')) {
      void this.router.navigate(['/lobby']);
      return;
    }
    void this.router.navigate(['/login']);
  }

  goToBegin(): void {
    this.menuOpen.set(false);
    if (typeof localStorage !== 'undefined' && localStorage.getItem('token')) {
      void this.router.navigate(['/lobby']);
      return;
    }
    void this.router.navigate(['/register']);
  }

  goToLobby(): void {
    this.menuOpen.set(false);
    this.goToPlay();
  }

  goToPlay(): void {
    this.menuOpen.set(false);
    const slide = this.currentSlide();
    const queryParams = { game: slide.gameType, seats: this.seats() };
    if (typeof localStorage !== 'undefined' && localStorage.getItem('token')) {
      void this.router.navigate(['/lobby'], { queryParams });
      return;
    }
    void this.router.navigate(['/login'], { queryParams });
  }
}

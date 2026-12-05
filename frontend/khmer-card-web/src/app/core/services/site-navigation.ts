import { Injectable, PLATFORM_ID, inject, signal } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';

import { ARENA_SLIDES } from '../../shared/data/arena-slides';

/**
 * Coordinates the persistent top navbar, active route highlighting, rules modal,
 * and selected showcase game across top-level routes so navigation never shifts layout.
 */
@Injectable({
  providedIn: 'root',
})
export class SiteNavigationService {
  private router = inject(Router);
  private platformId = inject(PLATFORM_ID);

  readonly activeGameIndex = signal(0);
  readonly showRulesModal = signal(false);
  readonly mobileMenuOpen = signal(false);
  readonly gamesDropdownOpen = signal(false);
  readonly isLoggedIn = signal(false);
  readonly currentPath = signal('/');
  readonly showSiteNavbar = signal(true);

  constructor() {
    this.syncFromUrl(this.router.url);
    this.refreshAuthState();

    this.router.events
      .pipe(filter((event): event is NavigationEnd => event instanceof NavigationEnd))
      .subscribe((event) => {
        this.syncFromUrl(event.urlAfterRedirects || event.url);
        this.refreshAuthState();
        this.mobileMenuOpen.set(false);
        this.gamesDropdownOpen.set(false);
      });

    if (isPlatformBrowser(this.platformId)) {
      window.addEventListener('storage', () => this.refreshAuthState());
    }
  }

  private syncFromUrl(rawUrl: string): void {
    const cleanPath = (rawUrl.split('?')[0] || '/').replace(/\/+$/, '') || '/';
    this.currentPath.set(cleanPath);
    const isTableOrRoom = cleanPath.startsWith('/room/') || cleanPath.startsWith('/game/');
    this.showSiteNavbar.set(!isTableOrRoom);
  }

  refreshAuthState(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    this.isLoggedIn.set(Boolean(localStorage.getItem('token')));
  }

  selectGame(index: number): void {
    const slide = ARENA_SLIDES[index];
    if (!slide) {
      return;
    }
    this.activeGameIndex.set(index);
    this.gamesDropdownOpen.set(false);
    this.mobileMenuOpen.set(false);

    if (this.currentPath() !== '/') {
      void this.router.navigate(['/'], {
        queryParams: { game: slide.gameType },
      });
    }
  }

  openRules(): void {
    this.gamesDropdownOpen.set(false);
    this.mobileMenuOpen.set(false);
    this.showRulesModal.set(true);
  }

  closeRules(): void {
    this.showRulesModal.set(false);
  }

  toggleGamesDropdown(): void {
    this.gamesDropdownOpen.update((open) => !open);
  }

  toggleMobileMenu(): void {
    this.mobileMenuOpen.update((open) => !open);
  }

  closeAllMenus(): void {
    this.gamesDropdownOpen.set(false);
    this.mobileMenuOpen.set(false);
  }
}

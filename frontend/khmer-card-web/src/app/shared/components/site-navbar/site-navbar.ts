import { Component, HostListener, computed, inject } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { SiteNavigationService } from '../../../core/services/site-navigation';
import { ARENA_SLIDES } from '../../data/arena-slides';
import { BrandLogo } from '../brand-logo/brand-logo';

@Component({
  selector: 'app-site-navbar',
  standalone: true,
  imports: [RouterLink, BrandLogo],
  templateUrl: './site-navbar.html',
})
export class SiteNavbar {
  readonly nav = inject(SiteNavigationService);
  private router = inject(Router);

  readonly slides = ARENA_SLIDES;
  readonly currentSlide = computed(
    () => this.slides[this.nav.activeGameIndex()] ?? this.slides[0],
  );

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.nav.showRulesModal()) {
      this.nav.closeRules();
      return;
    }
    this.nav.closeAllMenus();
  }

  enterGameLobby(): void {
    const slide = this.currentSlide();
    this.nav.closeRules();
    this.nav.closeAllMenus();
    const target = this.nav.isLoggedIn() ? '/lobby' : '/login';
    void this.router.navigate([target], {
      queryParams: { game: slide.gameType },
    });
  }

  goToLobby(): void {
    this.nav.closeAllMenus();
    const target = this.nav.isLoggedIn() ? '/lobby' : '/login';
    void this.router.navigate([target]);
  }
}

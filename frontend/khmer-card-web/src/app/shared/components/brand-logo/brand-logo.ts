import { Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';

/**
 * Custom Khmer Card Arena Liquid Glass crest + Geist medium wordmark matching favicon.svg.
 */
@Component({
  selector: 'app-brand-logo',
  standalone: true,
  imports: [RouterLink],
  template: `
    <a
      [routerLink]="linkTo"
      class="inline-flex items-center gap-2.5 text-base font-medium text-white no-underline transition-opacity hover:opacity-90"
      [attr.aria-label]="ariaLabel"
    >
      <svg
        width="28"
        height="28"
        viewBox="0 0 512 512"
        class="h-7 w-7 shrink-0 drop-shadow-[0_4px_12px_rgba(0,0,0,0.45)]"
        aria-hidden="true"
      >
        <defs>
          <linearGradient id="navTileBg" x1="0%" y1="0%" x2="100%" y2="100%">
            <stop offset="0%" stop-color="#111827" />
            <stop offset="100%" stop-color="#05070c" />
          </linearGradient>
          <linearGradient id="navGlassRim" x1="0%" y1="0%" x2="0%" y2="100%">
            <stop offset="0%" stop-color="#ffffff" stop-opacity="0.52" />
            <stop offset="100%" stop-color="#ffffff" stop-opacity="0.24" />
          </linearGradient>
          <linearGradient id="navGold" x1="0%" y1="0%" x2="100%" y2="100%">
            <stop offset="0%" stop-color="#fde047" />
            <stop offset="100%" stop-color="#d97706" />
          </linearGradient>
        </defs>
        <rect
          x="10"
          y="10"
          width="492"
          height="492"
          rx="116"
          fill="url(#navTileBg)"
          stroke="url(#navGlassRim)"
          stroke-width="14"
        />
        <g transform="translate(216 254) rotate(-14)">
          <rect
            x="-102"
            y="-142"
            width="204"
            height="284"
            rx="28"
            fill="#1e293b"
            stroke="#94a3b8"
            stroke-opacity="0.55"
            stroke-width="12"
          />
        </g>
        <g transform="translate(286 256) rotate(7)">
          <rect x="-102" y="-142" width="204" height="284" rx="28" fill="#f8fafc" />
          <path
            d="M0 -68 C-28 -36 -66 -6 -66 26 C-66 52 -44 68 -20 62 C-12 60 -6 54 -3 47 C-5 66 -13 78 -26 86 L26 86 C13 78 5 66 3 47 C6 54 12 60 20 62 C44 68 66 52 66 26 C66 -6 28 -36 0 -68 Z"
            fill="#0f172a"
          />
          <path d="M0 -14 Q4 8 26 12 Q4 16 0 38 Q-4 16 -26 12 Q-4 8 0 -14 Z" fill="url(#navGold)" />
        </g>
      </svg>
      <span>Khmer Arena</span>
    </a>
  `,
})
export class BrandLogo {
  @Input() linkTo = '/';
  @Input() ariaLabel = 'Khmer Card Arena home';
}

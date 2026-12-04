import { Component, Input } from '@angular/core';
import { GameType } from '../../../core/services/game';

/**
 * Animated 3D floating playing-card fan / dice centerpiece displayed at the hero center
 * in place of a static sphere, styled to match the dark Liquid Glass aesthetic.
 */
@Component({
  selector: 'app-hero-cards',
  standalone: true,
  template: `
    <div class="hero-cards-stage" aria-hidden="true">
      <!-- Subtle atmospheric back glow behind cards -->
      <div class="stage-aura"></div>

      @switch (gameType) {
        @case ('POK_DENG') {
          <div class="cards-cluster card-enter">
            <!-- Left card (Ace of Spades) -->
            <div class="play-card card-back-tilt float-a">
              <div class="card-corner top">
                <span>A</span>
                <span>♠</span>
              </div>
              <div class="card-pip-center">♠</div>
              <div class="card-corner bottom">
                <span>A</span>
                <span>♠</span>
              </div>
            </div>

            <!-- Center hero card (9 of Hearts - Natural 9) -->
            <div class="play-card card-main red natural-glow float-b">
              <div class="card-sheen"></div>
              <div class="card-corner top">
                <span>9</span>
                <span>♥</span>
              </div>
              <div class="card-pip-center">♥</div>
              <div class="card-corner bottom">
                <span>9</span>
                <span>♥</span>
              </div>
            </div>

            <!-- Right card (King of Diamonds) -->
            <div class="play-card card-right-tilt red float-c">
              <div class="card-corner top">
                <span>K</span>
                <span>♦</span>
              </div>
              <div class="card-pip-center">♦</div>
              <div class="card-corner bottom">
                <span>K</span>
                <span>♦</span>
              </div>
            </div>

            <!-- Floating frosted glass chip badge -->
            <div class="liquid-glass-surface chip-badge float-chip">
              <span>POK 9</span>
            </div>
          </div>
        }

        @case ('TIEN_LEN') {
          <div class="cards-cluster card-enter">
            <div class="play-card card-back-tilt float-a">
              <div class="card-corner top"><span>2</span><span>♠</span></div>
              <div class="card-pip-center">♠</div>
              <div class="card-corner bottom"><span>2</span><span>♠</span></div>
            </div>
            <div class="play-card card-main red natural-glow float-b">
              <div class="card-sheen"></div>
              <div class="card-corner top"><span>2</span><span>♥</span></div>
              <div class="card-pip-center">♥</div>
              <div class="card-corner bottom"><span>2</span><span>♥</span></div>
            </div>
            <div class="play-card card-right-tilt float-c">
              <div class="card-corner top"><span>2</span><span>♣</span></div>
              <div class="card-pip-center">♣</div>
              <div class="card-corner bottom"><span>2</span><span>♣</span></div>
            </div>
            <div class="liquid-glass-surface chip-badge float-chip">
              <span>BOMB ×2</span>
            </div>
          </div>
        }

        @case ('DICE') {
          <div class="cards-cluster card-enter">
            <!-- Backing card behind dice -->
            <div class="play-card card-back-tilt red float-a">
              <div class="card-corner top"><span>J</span><span>♥</span></div>
              <div class="card-pip-center">♥</div>
              <div class="card-corner bottom"><span>J</span><span>♥</span></div>
            </div>
            <div class="play-card card-right-tilt float-c">
              <div class="card-corner top"><span>Q</span><span>♠</span></div>
              <div class="card-pip-center">♠</div>
              <div class="card-corner bottom"><span>Q</span><span>♠</span></div>
            </div>

            <!-- 3 Tactile Floating Dice -->
            <div class="dice-trio float-b">
              <div class="hero-die die-left">6</div>
              <div class="hero-die die-center die-red">5</div>
              <div class="hero-die die-right die-red">4</div>
            </div>

            <div class="liquid-glass-surface chip-badge float-chip">
              <span>BIG · 15</span>
            </div>
          </div>
        }

        @default {
          <div class="cards-cluster card-enter">
            <div class="play-card card-back-tilt float-a">
              <div class="card-corner top"><span>Q</span><span>♣</span></div>
              <div class="card-pip-center">♣</div>
              <div class="card-corner bottom"><span>Q</span><span>♣</span></div>
            </div>
            <div class="play-card card-main red natural-glow float-b">
              <div class="card-sheen"></div>
              <div class="card-corner top"><span>9</span><span>♦</span></div>
              <div class="card-pip-center">♦</div>
              <div class="card-corner bottom"><span>9</span><span>♦</span></div>
            </div>
            <div class="play-card card-right-tilt float-c">
              <div class="card-corner top"><span>8</span><span>♠</span></div>
              <div class="card-pip-center">♠</div>
              <div class="card-corner bottom"><span>8</span><span>♠</span></div>
            </div>
            <div class="liquid-glass-surface chip-badge float-chip">
              <span>NATURAL 9</span>
            </div>
          </div>
        }
      }
    </div>
  `,
  styles: [
    `
      :host {
        display: block;
      }

      .hero-cards-stage {
        position: relative;
        width: 340px;
        height: 260px;
        display: flex;
        align-items: center;
        justify-content: center;
      }

      .stage-aura {
        position: absolute;
        width: 320px;
        height: 220px;
        border-radius: 9999px;
        background: radial-gradient(
          ellipse at center,
          rgba(235, 132, 66, 0.22) 0%,
          rgba(78, 134, 214, 0.16) 48%,
          transparent 75%
        );
        filter: blur(24px);
        pointer-events: none;
      }

      .cards-cluster {
        position: relative;
        width: 100%;
        height: 100%;
        display: flex;
        align-items: center;
        justify-content: center;
      }

      .play-card {
        position: absolute;
        width: 118px;
        height: 168px;
        border-radius: 16px;
        background: linear-gradient(155deg, #ffffff 0%, #eef2f7 100%);
        color: #111827;
        border: 1px solid rgba(255, 255, 255, 0.9);
        box-shadow:
          0 24px 48px rgba(0, 0, 0, 0.65),
          0 2px 6px rgba(255, 255, 255, 0.4) inset;
        display: flex;
        align-items: center;
        justify-content: center;
        user-select: none;
        overflow: hidden;
      }

      .play-card.red {
        color: #dc2626;
      }

      .play-card.natural-glow {
        box-shadow:
          0 0 0 1.5px rgba(255, 255, 255, 0.85),
          0 26px 56px rgba(0, 0, 0, 0.72),
          0 0 36px rgba(235, 132, 66, 0.24);
      }

      .card-back-tilt {
        transform: translateX(-68px) translateY(8px) rotate(-14deg);
        z-index: 1;
        filter: brightness(0.92);
      }

      .card-main {
        transform: translateY(-6px) rotate(-2deg);
        z-index: 3;
      }

      .card-right-tilt {
        transform: translateX(68px) translateY(12px) rotate(13deg);
        z-index: 2;
        filter: brightness(0.95);
      }

      .card-corner {
        position: absolute;
        display: flex;
        flex-direction: column;
        align-items: center;
        font-size: 1rem;
        font-weight: 700;
        line-height: 1;
      }

      .card-corner.top {
        top: 10px;
        left: 11px;
      }

      .card-corner.bottom {
        bottom: 10px;
        right: 11px;
        transform: rotate(180deg);
      }

      .card-pip-center {
        font-size: 3.1rem;
        line-height: 1;
      }

      .card-sheen {
        position: absolute;
        inset: -40%;
        background: linear-gradient(
          115deg,
          transparent 35%,
          rgba(255, 255, 255, 0.55) 50%,
          transparent 65%
        );
        animation: cardSheen 4.5s ease-in-out infinite;
        pointer-events: none;
      }

      .chip-badge {
        position: absolute;
        bottom: 12px;
        right: 26px;
        z-index: 4;
        border-radius: 9999px;
        padding: 6px 14px;
        font-size: 11px;
        font-weight: 600;
        letter-spacing: 0.08em;
        color: #ffffff;
      }

      .dice-trio {
        position: relative;
        z-index: 4;
        display: flex;
        align-items: center;
        gap: 10px;
        margin-top: 26px;
      }

      .hero-die {
        width: 58px;
        height: 58px;
        border-radius: 14px;
        background: linear-gradient(155deg, #ffffff 0%, #e5e7eb 100%);
        color: #111827;
        font-size: 1.65rem;
        font-weight: 800;
        display: flex;
        align-items: center;
        justify-content: center;
        box-shadow: 0 18px 34px rgba(0, 0, 0, 0.65);
      }

      .hero-die.die-red {
        color: #dc2626;
      }

      .die-left {
        transform: rotate(-10deg) translateY(4px);
      }

      .die-center {
        transform: translateY(-8px) scale(1.06);
      }

      .die-right {
        transform: rotate(9deg) translateY(6px);
      }

      .card-enter {
        animation: cardsPop 0.45s cubic-bezier(0.22, 1, 0.36, 1) both;
      }

      .float-a {
        animation: floatCardA 5.2s ease-in-out infinite;
      }

      .float-b {
        animation: floatCardB 4.6s ease-in-out infinite;
      }

      .float-c {
        animation: floatCardC 5.6s ease-in-out infinite;
      }

      .float-chip {
        animation: floatChip 4.2s ease-in-out infinite;
      }

      @keyframes cardsPop {
        from {
          opacity: 0;
          transform: scale(0.92) translateY(14px);
        }
        to {
          opacity: 1;
          transform: none;
        }
      }

      @keyframes cardSheen {
        0%,
        100% {
          transform: translateX(-60%) rotate(15deg);
        }
        50% {
          transform: translateX(65%) rotate(15deg);
        }
      }

      @keyframes floatCardA {
        0%,
        100% {
          transform: translateX(-68px) translateY(8px) rotate(-14deg);
        }
        50% {
          transform: translateX(-68px) translateY(-2px) rotate(-12.5deg);
        }
      }

      @keyframes floatCardB {
        0%,
        100% {
          transform: translateY(-6px) rotate(-2deg);
        }
        50% {
          transform: translateY(-16px) rotate(-0.5deg);
        }
      }

      @keyframes floatCardC {
        0%,
        100% {
          transform: translateX(68px) translateY(12px) rotate(13deg);
        }
        50% {
          transform: translateX(68px) translateY(2px) rotate(11.5deg);
        }
      }

      @keyframes floatChip {
        0%,
        100% {
          transform: translateY(0);
        }
        50% {
          transform: translateY(-7px);
        }
      }

      @media (prefers-reduced-motion: reduce) {
        .card-enter,
        .float-a,
        .float-b,
        .float-c,
        .float-chip,
        .card-sheen {
          animation: none !important;
        }
      }
    `,
  ],
})
export class HeroCards {
  @Input({ required: true }) gameType!: GameType;
}

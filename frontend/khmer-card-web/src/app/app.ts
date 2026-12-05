import { Component, ElementRef, ViewChild, afterNextRender, inject, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { BackendWarmupService } from './core/services/backend-warmup';
import { SiteNavigationService } from './core/services/site-navigation';
import { SiteNavbar } from './shared/components/site-navbar/site-navbar';

export const BG_VIDEO =
  'https://d8j0ntlcm91z4.cloudfront.net/user_38xzZboKViGWJOttwIXH07lWA1P/hf_20260511_230229_7c9bc431-46cf-489a-948d-e8144d8eb5d4.mp4';

@Component({
  imports: [RouterOutlet, SiteNavbar],
  selector: 'app-root',
  styleUrl: './app.css',
  templateUrl: './app.html',
})
export class App {
  protected readonly title = signal('khmer-card-web');
  readonly nav = inject(SiteNavigationService);
  private warmup = inject(BackendWarmupService);
  readonly bgVideo = BG_VIDEO;
  readonly marqueeCopies = [0, 1];
  readonly disclaimerText =
    'សូមគោរពជម្រាបជូនភ្ញៀវកិត្តិយស និងអ្នកទស្សនាទាំងអស់មេត្តាជ្រាបថា៖ Website នេះបង្កើតឡើងមិនមែនមានគោលបំណងក្នុងការបង្កើតល្បែងណាមួយទេ គ្រាន់តែបង្កើតឡើងក្នុងគោលបំណងសិក្សា និងស្រាវជ្រាវបច្ចេកវិទ្យាតែប៉ុណ្ណោះ។ សូមអភ័យទោសរាល់កំហុសឆ្គងដោយអចេតនា និងសូមថ្លែងអំណរគុណដោយសេចក្តីគោរពដ៏ខ្ពង់ខ្ពស់។';

  @ViewChild('bgVideoEl') private bgVideoEl?: ElementRef<HTMLVideoElement>;

  constructor() {
    afterNextRender(() => {
      this.warmup.warmUp();
      const video = this.bgVideoEl?.nativeElement;
      if (video && typeof video.play === 'function') {
        video.muted = true;
        try {
          const playResult = video.play();
          if (playResult && typeof playResult.catch === 'function') {
            void playResult.catch(() => {
              // Ignore browser autoplay block; ambient backdrop remains visible underneath.
            });
          }
        } catch {
          // Ignore environments like jsdom where HTMLMediaElement.play is unimplemented.
        }
      }
    });
  }
}

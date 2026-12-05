import { HttpErrorResponse } from '@angular/common/http';
import { TimeoutError } from 'rxjs';

import { isLocalOrLanHost } from './api-url';

function isTimeoutError(error: unknown): boolean {
  return (
    error instanceof TimeoutError ||
    (typeof error === 'object' && error !== null && (error as { name?: unknown }).name === 'TimeoutError')
  );
}

/** Extracts a readable error message from backend JSON, text, or network/timeout errors. */
export function extractErrorMessage(error: unknown, fallback: string): string {
  if (isTimeoutError(error)) {
    return 'Server កំពុងដាស់ពីស្ថានភាពគេងយូរបន្តិច (Render Free Tier)។ សូមចុចម្តងទៀតឥឡូវនេះ!';
  }

  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      const host =
        typeof window !== 'undefined' && window.location?.hostname ? window.location.hostname : 'localhost';
      if (isLocalOrLanHost(host)) {
        return 'Cannot reach the server. Make sure the backend is running on port 8080.';
      }
      return 'Server លើ Cloud កំពុងភ្ញាក់ឡើងវិញ ឬមិនទាន់ឆ្លើយតប។ សូមរង់ចាំប៉ុន្មានវិនាទី ហើយចុចម្តងទៀត។';
    }
    const body = error.error;
    if (typeof body === 'string' && body.trim()) {
      try {
        const parsed = JSON.parse(body) as { message?: string };
        if (parsed?.message) {
          return parsed.message;
        }
      } catch {
        return body;
      }
    }
    if (body && typeof body === 'object' && 'message' in body) {
      const msg = (body as { message?: unknown }).message;
      if (typeof msg === 'string' && msg.trim()) {
        return msg;
      }
    }
  }
  return fallback;
}

import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { BackendWarmupService } from './backend-warmup';

describe('BackendWarmupService', () => {
  let service: BackendWarmupService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(BackendWarmupService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should call /api/health?db=true once and transition status to ready', () => {
    service.warmUp();
    expect(service.status()).toBe('waking');

    // Duplicate call while in flight is ignored
    service.warmUp();

    const req = httpMock.expectOne((r) => r.url.endsWith('/api/health?db=true'));
    expect(req.request.method).toBe('GET');
    req.flush('Khmer Card Arena API is running!');

    expect(service.status()).toBe('ready');
  });
});

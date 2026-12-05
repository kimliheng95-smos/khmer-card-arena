import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';

import { authInterceptor } from './auth-interceptor';

describe('authInterceptor', () => {
  let http: HttpClient;
  let httpTesting: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    httpTesting = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
  });

  afterEach(() => {
    httpTesting.verify();
    localStorage.clear();
  });

  it('attaches Bearer token when stored', () => {
    localStorage.setItem('token', 'jwt-123');
    http.get('http://localhost:8080/api/users/me').subscribe();
    const req = httpTesting.expectOne('http://localhost:8080/api/users/me');
    expect(req.request.headers.get('Authorization')).toBe('Bearer jwt-123');
    req.flush({});
  });

  it('clears token and redirects on 401 from protected endpoints', () => {
    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    localStorage.setItem('token', 'expired-token');

    http.get('http://localhost:8080/api/users/me').subscribe({
      error: () => {},
    });
    const req = httpTesting.expectOne('http://localhost:8080/api/users/me');
    req.flush('Unauthorized', { status: 401, statusText: 'Unauthorized' });

    expect(localStorage.getItem('token')).toBeNull();
    expect(navigateSpy).toHaveBeenCalledWith(['/login']);
  });
});
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Login } from './login';

describe('Login', () => {
  let component: Login;
  let fixture: ComponentFixture<Login>;
  let httpMock: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Login],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              queryParamMap: convertToParamMap({ game: 'DICE', seats: '5' }),
            },
          },
        },
      ],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Login);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  afterEach(() => {
    httpMock.match((r) => r.url.includes('/api/health')).forEach((r) => r.flush('ok'));
    httpMock.verify();
  });

  it('should create and read game/seats carry-over query params', () => {
    expect(component).toBeTruthy();
    expect(component.selectedGame()).toBe('DICE');
    expect(component.selectedSeats()).toBe(5);
    expect(component.activeSlide().color).toBe('#9C84C8');
  });

  it('should reset loading state and show error when login request fails', () => {
    component.identifier = 'liheng';
    component.password = 'secret123';
    component.onLogin();

    expect(component.isLoading()).toBe(true);

    const req = httpMock.expectOne((r) => r.url.endsWith('/api/auth/login'));
    req.flush({ message: 'Invalid credentials' }, { status: 401, statusText: 'Unauthorized' });

    expect(component.isLoading()).toBe(false);
    expect(component.errorMessage()).toBe('Invalid credentials');
  });
});

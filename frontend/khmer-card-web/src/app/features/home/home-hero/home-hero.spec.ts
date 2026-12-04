import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HomeHero } from './home-hero';

describe('HomeHero', () => {
  let component: HomeHero;
  let fixture: ComponentFixture<HomeHero>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [HomeHero],
      providers: [provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(HomeHero);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('should create and default to Pok Deng slide with hero cards centerpiece', () => {
    expect(component).toBeTruthy();
    expect(component.currentSlide().gameType).toBe('POK_DENG');
    const hostEl = fixture.nativeElement as HTMLElement;
    expect(hostEl.querySelector('app-hero-cards')).not.toBeNull();
  });

  it('should clamp seat count when switching to Tien Len (max 4)', () => {
    component.adjustSeats(4);
    expect(component.seats()).toBe(6);

    component.jumpTo(1);
    expect(component.currentSlide().gameType).toBe('TIEN_LEN');
    expect(component.seats()).toBe(4);
  });

  it('should cycle slides, toggle mobile menu, and open rules modal', () => {
    component.go(1);
    expect(component.currentIndex()).toBe(1);
    component.go(-1);
    expect(component.currentIndex()).toBe(0);

    component.toggleMenu();
    expect(component.menuOpen()).toBe(true);

    component.openRules();
    expect(component.showRules()).toBe(true);
    component.closeRules();
    expect(component.showRules()).toBe(false);
  });
});

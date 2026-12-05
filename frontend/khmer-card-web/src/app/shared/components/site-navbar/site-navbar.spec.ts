import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { SiteNavbar } from './site-navbar';

describe('SiteNavbar', () => {
  let fixture: ComponentFixture<SiteNavbar>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SiteNavbar],
      providers: [provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(SiteNavbar);
    await fixture.whenStable();
  });

  it('should render persistent navigation links including Contact', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const navLinks = Array.from(compiled.querySelectorAll('nav a, nav button')).map((el) =>
      el.textContent?.trim(),
    );
    expect(navLinks).toContain('Home');
    expect(navLinks).toContain('Public Tables');
    expect(navLinks).toContain('Game Rules');
    expect(navLinks).toContain('Contact');
  });
});

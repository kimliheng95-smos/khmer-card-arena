import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([])],
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('should render looping background video, persistent navbar, router outlet, and disclaimer footer marquee', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('video')).not.toBeNull();
    expect(compiled.querySelector('app-site-navbar')).not.toBeNull();
    expect(compiled.querySelector('router-outlet')).not.toBeNull();
    const footer = compiled.querySelector('footer[aria-label="Educational purpose notice"]');
    expect(footer).not.toBeNull();
    expect(footer?.textContent).toContain('សូមគោរពជម្រាបជូន');
    expect(footer?.textContent).toContain('គោលបំណងសិក្សា');
  });
});

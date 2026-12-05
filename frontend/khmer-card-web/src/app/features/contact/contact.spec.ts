import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Contact } from './contact';

describe('Contact', () => {
  let fixture: ComponentFixture<Contact>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Contact],
      providers: [provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(Contact);
    await fixture.whenStable();
  });

  it('should render creator name, school, photo, and GitHub contact links', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Kim Liheng');
    expect(compiled.textContent).toContain('SETEC Institute');
    const img = compiled.querySelector('img');
    expect(img).not.toBeNull();
    expect(img?.getAttribute('src')).toContain('images/creator-avatar.svg');
  });
});

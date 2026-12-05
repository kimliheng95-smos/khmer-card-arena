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

  it('should render creator name, school, profile photo, and omit public source links', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Kim Liheng');
    expect(compiled.textContent).toContain('SETEC Institute');
    expect(compiled.textContent).not.toContain('View Source Repository');
    expect(compiled.textContent).not.toContain('GitHub Profile');
    const img = compiled.querySelector('img');
    expect(img).not.toBeNull();
    expect(img?.getAttribute('src')).toContain('images/creator-profile.jpg');
  });
});

import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { Navbar } from './navbar';

describe('Navbar (OIDC)', () => {
  const logout = vi.fn();

  function setup(user: { username: string; roles: string[] } | null) {
    logout.mockReset();
    TestBed.configureTestingModule({
      imports: [Navbar],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { isAuthenticated: () => user !== null, user: () => user, logout } },
      ],
    });
    const fixture = TestBed.createComponent(Navbar);
    fixture.detectChanges();
    return fixture;
  }

  const text = (f: ReturnType<typeof setup>) => (f.nativeElement as HTMLElement).textContent ?? '';

  it('render_whenAnonymous_thenOffersLoginOnlyAndNoRegistration', () => {
    const fixture = setup(null);

    expect(text(fixture)).toContain('Ingresar');
    expect(text(fixture)).not.toContain('Registrarse');
    expect(text(fixture)).not.toContain('Salir');
  });

  it('render_whenAuthenticated_thenShowsUsernameDashboardAndLogout', () => {
    const fixture = setup({ username: 'ana', roles: [] });

    expect(text(fixture)).toContain('ana');
    expect(text(fixture)).toContain('Dashboard');
    expect(text(fixture)).toContain('Salir');
  });

  it('themeToggle_whenClicked_thenSwitchesTheTheme', () => {
    localStorage.setItem('theme', 'light');
    const fixture = setup(null);
    const toggle = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button')).find(
      (b) => b.getAttribute('aria-label') === 'Cambiar tema',
    ) as HTMLButtonElement;

    toggle.click();

    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
  });

  it('logout_whenClickingExit_thenAsksTheProviderToCloseTheSession', () => {
    const fixture = setup({ username: 'ana', roles: [] });

    ((fixture.nativeElement as HTMLElement).querySelector('button') as HTMLButtonElement).click();

    expect(logout).toHaveBeenCalledOnce();
  });
});

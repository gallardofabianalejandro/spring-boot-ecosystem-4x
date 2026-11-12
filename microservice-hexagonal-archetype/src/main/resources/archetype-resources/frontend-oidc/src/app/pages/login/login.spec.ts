import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { Login } from './login';

describe('Login (OIDC)', () => {
  const login = vi.fn();

  function setup(returnUrl: string | null = null) {
    login.mockReset();
    TestBed.configureTestingModule({
      imports: [Login],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { login } },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(returnUrl ? { returnUrl } : {}) } } },
      ],
    });
    return TestBed.createComponent(Login);
  }

  it('init_whenNoReturnUrl_thenRedirectsToProviderAndComesBackToDashboard', () => {
    const fixture = setup();
    login.mockResolvedValue(undefined);

    fixture.detectChanges();

    expect(login).toHaveBeenCalledWith('/dashboard');
  });

  it('init_whenInternalReturnUrl_thenComesBackThere', () => {
    const fixture = setup('/dashboard/profile');
    login.mockResolvedValue(undefined);

    fixture.detectChanges();

    expect(login).toHaveBeenCalledWith('/dashboard/profile');
  });

  it.each(['https://evil.example/phish', '//evil.example', 'javascript:alert(1)'])(
    'init_whenReturnUrlIsExternal_thenIgnoresItAndUsesDashboard(%s)',
    (returnUrl) => {
      const fixture = setup(returnUrl);
      login.mockResolvedValue(undefined);

      fixture.detectChanges();

      expect(login).toHaveBeenCalledWith('/dashboard');
    },
  );

  it('init_whenProviderUnreachable_thenShowsAMessage', async () => {
    const fixture = setup();
    login.mockRejectedValue(new Error('config'));

    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')?.textContent).toContain('proveedor de login');
  });
});

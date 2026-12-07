import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { Dashboard } from './dashboard';

describe('Dashboard (OIDC)', () => {
  let http: HttpTestingController;

  function setup() {
    TestBed.configureTestingModule({
      imports: [Dashboard],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: AuthService, useValue: { user: () => ({ username: 'ana', roles: [] }) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Dashboard);
    fixture.detectChanges();
    return fixture;
  }

  const text = (f: ReturnType<typeof setup>) => {
    f.detectChanges();
    return (f.nativeElement as HTMLElement).textContent ?? '';
  };

  afterEach(() => http.verify());

  it('init_whenServerAcceptsTheToken_thenShowsUserAndRolesFromTheServer', () => {
    const fixture = setup();

    http.expectOne('/api/me').flush({ username: 'ana', roles: ['ADMIN', 'USER'] });

    expect(text(fixture)).toContain('Sesión iniciada como');
    expect(text(fixture)).toContain('ADMIN');
    expect(text(fixture)).toContain('USER');
  });

  it('init_whenServerHasNoRoles_thenSaysNone', () => {
    const fixture = setup();

    http.expectOne('/api/me').flush({ username: 'ana', roles: [] });

    expect(text(fixture)).toContain('(ninguno)');
  });

  // sample:begin
  it('render_whenRendered_thenOffersAShortcutToItems', () => {
    const fixture = setup();
    http.expectOne('/api/me').flush({ username: 'ana', roles: [] });
    fixture.detectChanges();

    const link = (fixture.nativeElement as HTMLElement).querySelector('a[href="/items"]');

    expect(link?.textContent).toContain('Items');
  });

  // sample:end
  it('init_whenServerRejectsTheToken_thenShowsAnErrorMessage', () => {
    const fixture = setup();

    http.expectOne('/api/me').flush({}, { status: 401, statusText: 'Unauthorized' });

    expect(text(fixture)).toContain('El servidor no aceptó la sesión');
  });
});

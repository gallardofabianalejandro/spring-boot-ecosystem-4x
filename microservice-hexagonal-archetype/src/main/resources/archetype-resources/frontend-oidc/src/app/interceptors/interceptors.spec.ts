import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AuthService } from '../services/auth.service';
import { authInterceptor } from './auth.interceptor';

describe('authInterceptor (OIDC)', () => {
  let token: string | null;
  let client: HttpClient;
  let http: HttpTestingController;

  beforeEach(() => {
    token = null;
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { getAccessToken: () => token } },
      ],
    });
    client = TestBed.inject(HttpClient);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('intercept_whenSignedIn_thenAddsBearerToApiRequests', () => {
    token = 'access-1';

    client.get('/api/me').subscribe();

    expect(http.expectOne('/api/me').request.headers.get('Authorization')).toBe('Bearer access-1');
  });

  it('intercept_whenRequestGoesToAnotherOrigin_thenNeverLeaksTheToken', () => {
    token = 'access-1';

    client.get('https://example.com/api/items').subscribe();

    expect(http.expectOne('https://example.com/api/items').request.headers.has('Authorization')).toBe(false);
  });

  it('intercept_whenNotApiPath_thenNoAuthorizationHeader', () => {
    token = 'access-1';

    client.get('/assets/logo.svg').subscribe();

    expect(http.expectOne('/assets/logo.svg').request.headers.has('Authorization')).toBe(false);
  });

  it('intercept_whenAnonymous_thenNoAuthorizationHeader', () => {
    client.get('/api/auth/config').subscribe();

    expect(http.expectOne('/api/auth/config').request.headers.has('Authorization')).toBe(false);
  });
});

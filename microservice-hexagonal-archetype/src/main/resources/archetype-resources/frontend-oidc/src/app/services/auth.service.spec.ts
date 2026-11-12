import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { User as OidcUser, UserManager } from 'oidc-client-ts';
import { AuthService, USER_MANAGER_FACTORY } from './auth.service';

describe('AuthService (OIDC)', () => {
  const handlers: { loaded?: (u: OidcUser) => void; unloaded?: () => void; expired?: () => void } = {};
  const manager = {
    getUser: vi.fn(),
    signinRedirect: vi.fn(),
    signinRedirectCallback: vi.fn(),
    signoutRedirect: vi.fn(),
    events: {
      addUserLoaded: vi.fn((cb) => (handlers.loaded = cb)),
      addUserUnloaded: vi.fn((cb) => (handlers.unloaded = cb)),
      addAccessTokenExpired: vi.fn((cb) => (handlers.expired = cb)),
    },
  };
  const factory = vi.fn(() => manager as unknown as UserManager);
  let service: AuthService;
  let http: HttpTestingController;

  const oidcUser = (over: Partial<Record<string, unknown>> = {}) =>
    ({ access_token: 'tok-1', expired: false, profile: { sub: 'sub-1', preferred_username: 'ana' }, state: '/dashboard', ...over }) as unknown as OidcUser;

  beforeEach(() => {
    Object.values(manager).forEach((m) => typeof m === 'function' && 'mockReset' in m && (m as ReturnType<typeof vi.fn>).mockReset());
    factory.mockClear();
    window.history.replaceState({}, '', '/');
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: USER_MANAGER_FACTORY, useValue: factory }],
    });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function answerConfig(): void {
    http.expectOne('/api/auth/config').flush({ authority: 'http://idp.test/realms/x', clientId: 'my-spa' });
  }

  async function run<T>(action: Promise<T>): Promise<T> {
    await Promise.resolve();
    answerConfig();
    return action;
  }

  it('init_whenConfigLoaded_thenBuildsClientWithCodeFlowAndPkceDefaults', async () => {
    manager.getUser.mockResolvedValue(null);

    await run(service.init());

    const settings = factory.mock.calls[0] as unknown as [Record<string, unknown>];
    expect(settings[0]).toMatchObject({
      authority: 'http://idp.test/realms/x',
      client_id: 'my-spa',
      response_type: 'code',
      scope: 'openid profile',
      automaticSilentRenew: true,
    });
  });

  it('init_whenSessionStored_thenRestoresUserAndToken', async () => {
    manager.getUser.mockResolvedValue(oidcUser());

    await run(service.init());

    expect(service.user()).toEqual({ username: 'ana', roles: [] });
    expect(service.getAccessToken()).toBe('tok-1');
    expect(service.isAuthenticated()).toBe(true);
  });

  it('init_whenStoredSessionExpired_thenStaysAnonymous', async () => {
    manager.getUser.mockResolvedValue(oidcUser({ expired: true }));

    await run(service.init());

    expect(service.isAuthenticated()).toBe(false);
    expect(service.getAccessToken()).toBeNull();
  });

  it('init_whenNoPreferredUsername_thenUsesSubject', async () => {
    manager.getUser.mockResolvedValue(oidcUser({ profile: { sub: 'sub-9' } }));

    await run(service.init());

    expect(service.user()?.username).toBe('sub-9');
  });

  it('init_whenReturningFromProvider_thenCompletesLoginAndCleansTheUrl', async () => {
    window.history.replaceState({}, '', '/?code=abc&state=xyz');
    manager.signinRedirectCallback.mockResolvedValue(oidcUser({ state: '/dashboard/profile' }));

    await run(service.init());

    expect(manager.signinRedirectCallback).toHaveBeenCalledOnce();
    expect(service.isAuthenticated()).toBe(true);
    expect(window.location.pathname + window.location.search).toBe('/dashboard/profile');
  });

  it('init_whenConfigEndpointFails_thenStaysAnonymousWithoutThrowing', async () => {
    const done = service.init();
    await Promise.resolve();
    http.expectOne('/api/auth/config').flush({}, { status: 500, statusText: 'Server Error' });

    await expect(done).resolves.toBeUndefined();
    expect(service.isAuthenticated()).toBe(false);
  });

  it('init_whenProviderCallbackFails_thenStaysAnonymousWithoutThrowing', async () => {
    window.history.replaceState({}, '', '/?code=abc&state=xyz');
    manager.signinRedirectCallback.mockRejectedValue(new Error('state invalido'));

    await expect(run(service.init())).resolves.toBeUndefined();
    expect(service.isAuthenticated()).toBe(false);
  });

  it('login_whenCalled_thenRedirectsToProviderKeepingReturnUrlAsState', async () => {
    manager.signinRedirect.mockResolvedValue(undefined);

    await run(service.login('/dashboard/x'));

    expect(manager.signinRedirect).toHaveBeenCalledWith({ state: '/dashboard/x' });
  });

  it('logout_whenCalled_thenRedirectsToProviderLogout', async () => {
    manager.signoutRedirect.mockResolvedValue(undefined);

    await run(service.logout());

    expect(manager.signoutRedirect).toHaveBeenCalledOnce();
  });

  it('events_whenTokenRenewedOrExpired_thenStateFollowsTheLibrary', async () => {
    manager.getUser.mockResolvedValue(oidcUser());
    await run(service.init());

    handlers.loaded?.(oidcUser({ access_token: 'tok-2' }));
    expect(service.getAccessToken()).toBe('tok-2');

    handlers.expired?.();
    expect(service.isAuthenticated()).toBe(false);
    expect(service.getAccessToken()).toBeNull();
  });
});

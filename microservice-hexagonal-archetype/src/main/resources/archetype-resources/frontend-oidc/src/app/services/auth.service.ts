import { HttpClient } from '@angular/common/http';
import { Injectable, InjectionToken, computed, inject, signal } from '@angular/core';
import { User as OidcUser, UserManager, UserManagerSettings, WebStorageStateStore } from 'oidc-client-ts';
import { firstValueFrom } from 'rxjs';
import { User } from '../models/auth.model';

interface OidcConfig {
  authority: string;
  clientId: string;
}

/** Fabrica del UserManager: se inyecta para poder reemplazarla en los tests. */
export const USER_MANAGER_FACTORY = new InjectionToken<(settings: UserManagerSettings) => UserManager>(
  'USER_MANAGER_FACTORY',
  { providedIn: 'root', factory: () => (settings) => new UserManager(settings) },
);

/**
 * Unico punto que conoce el proveedor de login (OpenID Connect, Authorization Code + PKCE). Las paginas solo usan
 * user, isAuthenticated, login() y logout().
 *
 * La URL del proveedor y el cliente salen de GET /api/auth/config (una sola fuente: el backend), asi que cambiarlos
 * no requiere recompilar. Los tokens los guarda la libreria en sessionStorage (practica estandar de SPA).
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly createManager = inject(USER_MANAGER_FACTORY);
  private manager: UserManager | null = null;
  private readonly currentUser = signal<User | null>(null);
  private readonly accessToken = signal<string | null>(null);

  readonly user = this.currentUser.asReadonly();
  readonly isAuthenticated = computed(() => this.currentUser() !== null);

  getAccessToken(): string | null {
    return this.accessToken();
  }

  /**
   * Al arrancar: arma el cliente, completa el login si volvemos del proveedor o recupera la sesion guardada.
   * Nunca falla: si no se puede, el usuario queda anonimo.
   */
  async init(): Promise<void> {
    try {
      const manager = await this.ensureManager();
      if (this.isReturningFromProvider()) {
        const user = await manager.signinRedirectCallback();
        this.apply(user);
        window.history.replaceState({}, document.title, typeof user.state === 'string' ? user.state : '/');
      } else {
        const stored = await manager.getUser();
        if (stored && !stored.expired) {
          this.apply(stored);
        }
      }
    } catch {
      this.clear();
    }
  }

  /** Redirige al proveedor. returnUrl vuelve con el usuario ya autenticado. */
  async login(returnUrl = '/dashboard'): Promise<void> {
    const manager = await this.ensureManager();
    await manager.signinRedirect({ state: returnUrl });
  }

  async logout(): Promise<void> {
    const manager = await this.ensureManager();
    await manager.signoutRedirect();
  }

  private async ensureManager(): Promise<UserManager> {
    if (this.manager) {
      return this.manager;
    }
    const config = await firstValueFrom(this.http.get<OidcConfig>('/api/auth/config'));
    const manager = this.createManager({
      authority: config.authority,
      client_id: config.clientId,
      redirect_uri: `${window.location.origin}/`,
      post_logout_redirect_uri: `${window.location.origin}/`,
      response_type: 'code',
      scope: 'openid profile',
      automaticSilentRenew: true,
      userStore: new WebStorageStateStore({ store: window.sessionStorage }),
    });
    manager.events.addUserLoaded((user) => this.apply(user));
    manager.events.addUserUnloaded(() => this.clear());
    manager.events.addAccessTokenExpired(() => this.clear());
    this.manager = manager;
    return manager;
  }

  private isReturningFromProvider(): boolean {
    const params = new URLSearchParams(window.location.search);
    return params.has('code') && params.has('state');
  }

  private apply(user: OidcUser): void {
    const profile = user.profile;
    this.accessToken.set(user.access_token);
    // Los roles los muestra GET /api/me (lo que valida el servidor); aca solo hace falta el nombre.
    this.currentUser.set({ username: (profile['preferred_username'] as string | undefined) ?? profile.sub, roles: [] });
  }

  private clear(): void {
    this.accessToken.set(null);
    this.currentUser.set(null);
  }
}

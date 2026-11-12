import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../../services/auth.service';

/** No tiene formulario: el usuario y la clave se piden en el proveedor. Esta pagina solo lo redirige. */
@Component({
  selector: 'app-login',
  imports: [RouterLink],
  templateUrl: './login.html',
})
export class Login implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);

  protected readonly error = signal<string | null>(null);

  ngOnInit(): void {
    this.auth.login(this.safeReturnUrl()).catch(() => {
      this.error.set('No se pudo contactar al proveedor de login. Verificá que esté en marcha e intentá de nuevo.');
    });
  }

  /** Solo rutas internas: un returnUrl absoluto o "//host" seria una redireccion abierta. */
  private safeReturnUrl(): string {
    const target = this.route.snapshot.queryParamMap.get('returnUrl');
    return target && target.startsWith('/') && !target.startsWith('//') ? target : '/dashboard';
  }
}

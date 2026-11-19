import { HttpClient } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../services/auth.service';

interface ServerView {
  username: string;
  roles: string[];
}

@Component({
  selector: 'app-dashboard',
  imports: [RouterLink],
  templateUrl: './dashboard.html',
})
export class Dashboard implements OnInit {
  private readonly http = inject(HttpClient);
  protected readonly auth = inject(AuthService);

  /** Lo que el servidor ve en el token (GET /api/me): demuestra que el Bearer llega y que los roles se leen del token. */
  protected readonly serverView = signal<ServerView | null>(null);
  protected readonly error = signal<string | null>(null);

  ngOnInit(): void {
    this.http.get<ServerView>('/api/me').subscribe({
      next: (view) => this.serverView.set(view),
      error: () => this.error.set('El servidor no aceptó la sesión. Probá salir y volver a ingresar.'),
    });
  }
}

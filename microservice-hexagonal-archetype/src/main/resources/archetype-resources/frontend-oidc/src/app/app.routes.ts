import { Routes } from '@angular/router';
import { authGuard } from './guards/auth.guard';

// Sin pagina de registro: los usuarios viven en el proveedor de login.
// Toda ruta nueva tambien va en AngularForwardController (el backend solo entrega al SPA su lista explicita).
export const routes: Routes = [
  { path: '', title: 'Inicio', loadComponent: () => import('./pages/home/home').then((m) => m.Home) },
  { path: 'login', title: 'Ingresar', loadComponent: () => import('./pages/login/login').then((m) => m.Login) },
  {
    path: 'dashboard',
    title: 'Dashboard',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/dashboard/dashboard').then((m) => m.Dashboard),
  },
  // sample:begin
  {
    path: 'items',
    title: 'Items',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/items/items').then((m) => m.Items),
  },
  // sample:end
  {
    path: 'forbidden',
    title: 'Sin permiso',
    loadComponent: () => import('./pages/forbidden/forbidden').then((m) => m.Forbidden),
  },
  {
    path: 'server-error',
    title: 'Error del servidor',
    loadComponent: () => import('./pages/server-error/server-error').then((m) => m.ServerError),
  },
  {
    path: '**',
    title: 'Página no encontrada',
    loadComponent: () => import('./pages/not-found/not-found').then((m) => m.NotFound),
  },
];

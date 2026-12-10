import { expect, test } from '@playwright/test';
import { login, USER } from './support';

test('sin sesion, el panel manda al login', async ({ page }) => {
  await page.goto('/dashboard');
  await expect(page).toHaveURL(/\/login/);
});

test('con contraseña incorrecta muestra el error', async ({ page }) => {
  await page.goto('/login');
  await page.getByLabel('Usuario').fill(USER);
  await page.getByLabel('Contraseña').fill('incorrecta');
  await page.getByRole('button', { name: 'Entrar' }).click();
  await expect(page.getByText('Usuario o contraseña incorrectos.')).toBeVisible();
});

test('con la contraseña correcta entra al panel y puede salir', async ({ page }) => {
  await login(page);
  await expect(page.getByRole('main')).toContainText(USER);
  await page.getByRole('button', { name: 'Salir' }).click();
  await expect(page.getByText('Sesión cerrada.')).toBeVisible();
});

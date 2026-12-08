import { expect, test } from '@playwright/test';
import { login } from './support';

// El CRUD de ejemplo solo tiene pantalla de alta, en el panel. Borrar junto con el ejemplo.
test.beforeEach(async ({ page }) => {
  await login(page);
});

test('crea un item de ejemplo sin salir del panel', async ({ page }) => {
  const name = `e2e-${Date.now()}`;
  await page.getByPlaceholder('Nombre').fill(name);
  await page.getByRole('button', { name: 'Crear' }).click();
  await expect(page.getByText('Creado:')).toContainText(name);
  await expect(page).toHaveURL(/\/dashboard$/);
});

test('un nombre en blanco muestra el error', async ({ page }) => {
  await page.getByPlaceholder('Nombre').fill('   ');
  await page.getByRole('button', { name: 'Crear' }).click();
  await expect(page.getByText('El nombre es obligatorio')).toBeVisible();
});

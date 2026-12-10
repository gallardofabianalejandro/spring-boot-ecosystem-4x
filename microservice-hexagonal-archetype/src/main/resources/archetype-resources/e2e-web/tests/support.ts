import { expect, type Locator, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

const capabilities: string[] = JSON.parse(
  readFileSync(join(__dirname, '..', '..', '.platform.json'), 'utf-8'),
).capabilities.split(',');
// web-ui-users y web-ui-hybrid guardan los usuarios en base; web-ui solo tiene un usuario fijo.
const usersInDb = capabilities.includes('web-ui-users') || capabilities.includes('web-ui-hybrid');

export const USER = process.env.E2E_USER || (usersInDb ? 'e2e-user' : 'admin');
export const PASSWORD = process.env.E2E_PASSWORD || (usersInDb ? 'e2e-password-local' : 'admin');

/** Alta del usuario de prueba (el registro solo existe con el perfil local). Repetirla no falla. */
async function register(page: Page) {
  await page.goto('/register');
  await page.getByLabel('Usuario').fill(USER);
  await page.getByLabel('Contraseña').fill(PASSWORD);
  await page.getByRole('button', { name: 'Crear cuenta' }).click();
  await expect(page.getByText(/Cuenta creada|Ese usuario ya existe/)).toBeVisible();
}

export async function login(page: Page) {
  if (usersInDb && !process.env.E2E_USER) {
    await register(page);
  }
  await page.goto('/login');
  await page.getByLabel('Usuario').fill(USER);
  await page.getByLabel('Contraseña').fill(PASSWORD);
  await page.getByRole('button', { name: 'Entrar' }).click();
  await expect(page).toHaveURL(/\/dashboard/);
}

/** Fila del listado que enlaza a ese registro, avanzando de pagina si hace falta. */
export async function findRow(page: Page, path: string, id: string): Promise<Locator> {
  await page.goto(path);
  const row = page.locator('main table tbody tr').filter({ has: page.locator(`a[href="${path}/${id}"]`) });
  const next = page.getByRole('link', { name: 'Siguiente' });
  for (let number = 1; (await row.count()) === 0 && (await next.count()) > 0; number++) {
    await next.click();
    await expect(page).toHaveURL(new RegExp(`page=${number}$`));
  }
  await expect(row).toHaveCount(1);
  return row;
}

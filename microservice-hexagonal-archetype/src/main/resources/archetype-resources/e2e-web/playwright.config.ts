import { defineConfig, devices } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

// Sin BASE_URL levanta la app con el perfil local en el puerto 8089 (E2E_PORT lo cambia).
const externalUrl = process.env.BASE_URL;
const port = process.env.E2E_PORT || '8089';
const baseURL = externalUrl || `http://localhost:${port}`;

// Con estas capacidades la app necesita los servicios de compose.yml: Spring Boot los levanta y hace falta Docker.
// DB_URL (base ya levantada) o la ausencia de esas capacidades apagan compose.
const capabilities: string[] = JSON.parse(
  readFileSync(join(__dirname, '..', '.platform.json'), 'utf-8'),
).capabilities.split(',');
const needsInfra = ['persistence', 'redis', 'mongo', 'kafka', 'jms', 'rabbitmq', 'mail'].some((c) =>
  capabilities.includes(c),
);
const useCompose = needsInfra && !process.env.DB_URL;

export default defineConfig({
  testDir: './tests',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: { baseURL, trace: 'retain-on-failure', screenshot: 'only-on-failure' },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: externalUrl
    ? undefined
    : {
        command: 'mvn -q spring-boot:run',
        cwd: '..',
        url: `${baseURL}/actuator/health`,
        env: {
          PORT: port,
          SPRING_PROFILES_ACTIVE: 'local',
          SPRING_DOCKER_COMPOSE_ENABLED: String(useCompose),
        },
        reuseExistingServer: false,
        timeout: useCompose ? 600_000 : 240_000,
      },
});

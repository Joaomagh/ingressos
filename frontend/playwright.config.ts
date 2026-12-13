import { defineConfig, devices } from '@playwright/test';

/**
 * Testes ponta a ponta do fluxo da demo. Precisam da API em :8080 com o gateway
 * simulado (sem CREDPAY_API_KEY) e de um banco com os dados de demonstração.
 * O site sobe sozinho pelo `ng serve` se ainda não estiver no ar.
 *
 *   npm run e2e       # testes no desktop e no celular
 *   npm run prints    # regera os prints do README em docs/prints
 */
const desktop = { ...devices['Desktop Chrome'], viewport: { width: 1280, height: 800 }, colorScheme: 'dark' as const };

export default defineConfig({
  testDir: './e2e',
  timeout: 30_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  workers: 1,
  retries: process.env['CI'] ? 1 : 0,
  forbidOnly: !!process.env['CI'],
  reporter: process.env['CI'] ? [['github'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: 'http://localhost:4200',
    locale: 'pt-BR',
    timezoneId: 'America/Fortaleza',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'desktop', testIgnore: 'prints.spec.ts', use: desktop },
    { name: 'celular', testIgnore: 'prints.spec.ts', use: { ...devices['Pixel 7'] } },
    { name: 'prints', testMatch: 'prints.spec.ts', use: { ...desktop, contextOptions: { reducedMotion: 'reduce' } } },
  ],
  webServer: {
    command: 'npm start',
    url: 'http://localhost:4200',
    reuseExistingServer: !process.env['CI'],
    timeout: 120_000,
  },
});

import { Page, expect, test } from '@playwright/test';
import { codigoDoIngresso, comprar, entrarComoProdutor } from './apoio';

// Gera os prints do README: npm run prints
const destino = (nome: string) => `../docs/prints/${nome}.png`;

/** Espera transições e animações terminarem antes de fotografar. */
async function foto(page: Page, nome: string) {
  await page.evaluate(() =>
    Promise.all(
      document
        .getAnimations()
        .filter((a) => a.effect?.getTiming().iterations !== Infinity)
        .map((a) => a.finished.catch(() => undefined)),
    ),
  );
  await page.waitForTimeout(300);
  await page.screenshot({ path: destino(nome) });
}

test('prints do README', async ({ page }) => {
  // Avisos flutuantes cobrem parte da tela; nos prints eles ficam escondidos.
  await page.addInitScript(() => {
    document.addEventListener('DOMContentLoaded', () => {
      const estilo = document.createElement('style');
      estilo.textContent = 'app-toaster { display: none !important; }';
      document.head.appendChild(estilo);
    });
  });

  await page.goto('/');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await expect(page.locator('.skeleton')).toHaveCount(0);
  await foto(page, '1-vitrine');

  await page.goto('/eventos/workshop-spring-boot-do-zero-ao-deploy');
  await expect(page.getByRole('radiogroup')).toBeVisible();
  await foto(page, '2-evento');

  await comprar(page, 'conferencia-arquitetura-em-producao', /Dia 1/, 'Ana Souza');
  await expect(codigoDoIngresso(page)).toBeVisible({ timeout: 15_000 });
  await foto(page, '3-pedido');
  const codigo = (await codigoDoIngresso(page).textContent())!.trim();

  await entrarComoProdutor(page);
  await expect(page.getByRole('table')).toBeVisible();
  await foto(page, '4-painel');

  await page.getByRole('row', { name: /Conferência Arquitetura/ }).getByRole('link', { name: 'Check-in' }).click();
  const campo = page.getByRole('textbox', { name: 'Código do ingresso' });
  await campo.fill(codigo);
  await campo.press('Enter');
  await expect(page.getByText('Entrada liberada', { exact: true })).toBeVisible();
  await foto(page, '5-checkin');
});

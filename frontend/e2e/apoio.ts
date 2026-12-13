import { Page, expect } from '@playwright/test';

/** Escolhe o ingresso na página do evento, segue para o checkout e paga. */
export async function comprar(page: Page, slug: string, tipo: RegExp, nome = 'Pessoa Teste') {
  await page.goto(`/eventos/${slug}`);
  await page.getByRole('radio', { name: tipo }).click();
  await page.getByRole('button', { name: /Continuar para pagamento|Garantir inscrição/ }).click();
  await expect(page).toHaveURL(/\/checkout/);
  await page.getByLabel('Nome completo').fill(nome);
  await page.getByLabel('E-mail').fill('teste@exemplo.com');
  await page.getByRole('button', { name: /^(Pagar|Confirmar|Garantir)/ }).click();
  await expect(page).toHaveURL(/\/pedidos\/[0-9a-f-]+/);
}

export const codigoDoIngresso = (page: Page) => page.getByText(/^ING-[A-Z0-9]{20}$/).first();

export async function entrarComoProdutor(page: Page) {
  await page.goto('/produtor/entrar');
  await page.getByRole('button', { name: 'Entrar como produtor demo' }).click();
  await expect(page).toHaveURL(/\/produtor$/);
  // Espera o painel carregar e a transição de página terminar antes de seguir.
  await expect(page.getByRole('region', { name: 'Indicadores' })).toBeVisible();
  await page.evaluate(() => document.getAnimations().filter((a) => a.effect?.getTiming().iterations !== Infinity).forEach((a) => a.finish()));
}

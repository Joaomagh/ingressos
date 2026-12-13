import { expect, test } from '@playwright/test';
import { codigoDoIngresso, comprar } from './apoio';

test.describe('compra', () => {
  test('evento gratuito confirma na hora e emite o ingresso', async ({ page }) => {
    await comprar(page, 'live-observabilidade-na-pratica', /Gratuito/);
    await expect(page.getByText('Confirmado', { exact: true })).toBeVisible();
    await expect(codigoDoIngresso(page)).toBeVisible();
    await expect(page.getByRole('img', { name: /QR code/i }).first()).toBeVisible();
  });

  test('pagamento até R$ 1.000 é aprovado e a página atualiza sozinha', async ({ page }) => {
    await comprar(page, 'conferencia-arquitetura-em-producao', /Dia 1/);
    // O pedido nasce aguardando; a aprovação chega pelo SSE, sem recarregar a página.
    await expect(page.getByText('Confirmado', { exact: true })).toBeVisible({ timeout: 15_000 });
    await expect(page.getByText(/Aprovado · R\$\s?490,00/)).toBeVisible();
    await expect(codigoDoIngresso(page)).toBeVisible();
  });

  test('pagamento acima de R$ 1.000 é recusado', async ({ page }) => {
    await comprar(page, 'conferencia-arquitetura-em-producao', /Passe completo/);
    await expect(page.getByText('Pagamento recusado', { exact: true })).toBeVisible({ timeout: 15_000 });
    await expect(codigoDoIngresso(page)).toHaveCount(0);
  });

  test('checkout mostra os erros de validação por campo', async ({ page }) => {
    await page.goto('/eventos/live-observabilidade-na-pratica');
    await page.getByRole('button', { name: 'Garantir inscrição' }).click();
    await page.getByRole('button', { name: /^(Confirmar|Garantir)/ }).click();
    await expect(page.getByLabel('Nome completo')).toHaveAttribute('aria-invalid', 'true');
    await expect(page.getByLabel('E-mail')).toHaveAttribute('aria-invalid', 'true');
  });
});

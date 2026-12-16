import { expect, test } from '@playwright/test';
import { codigoDoIngresso, comprar, entrarComoProdutor } from './apoio';

test('o painel exige login', async ({ page }) => {
  await page.goto('/produtor');
  await expect(page).toHaveURL(/\/produtor\/entrar$/);
});

test('check-in libera na primeira leitura e nega na segunda', async ({ page }) => {
  await comprar(page, 'conferencia-arquitetura-em-producao', /Dia 1/, 'Participante Check-in');
  await expect(codigoDoIngresso(page)).toBeVisible({ timeout: 15_000 });
  const codigo = (await codigoDoIngresso(page).textContent())!.trim();

  await entrarComoProdutor(page);
  await page.getByRole('row', { name: /Conferência Arquitetura/ }).getByRole('link', { name: 'Check-in' }).click();
  await expect(page.getByRole('heading', { name: 'Check-in' })).toBeVisible();

  const campo = page.getByRole('textbox', { name: 'Código do ingresso' });
  await campo.fill(codigo);
  await campo.press('Enter');
  await expect(page.getByText('Entrada liberada', { exact: true })).toBeVisible();
  await expect(page.getByRole('status').filter({ hasText: 'Entrada liberada' })).toContainText('Participante Check-in');

  await campo.fill(codigo);
  await campo.press('Enter');
  await expect(page.getByText('Entrada negada', { exact: true })).toBeVisible();
});

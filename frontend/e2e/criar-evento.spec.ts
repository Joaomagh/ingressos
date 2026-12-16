import { expect, test } from '@playwright/test';
import { entrarComoProdutor } from './apoio';

/** "2027-03-10T19:00" daqui a N dias, no formato do input datetime-local. */
function daquiA(dias: number, hora: number): string {
  const d = new Date(Date.now() + dias * 86_400_000);
  d.setHours(hora, 0, 0, 0);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:00`;
}

test('produtor cria um evento e ele aparece na vitrine', async ({ page }) => {
  const titulo = `Meetup E2E ${Date.now()}`;
  await entrarComoProdutor(page);
  await page.getByRole('link', { name: 'Novo evento' }).click();
  await expect(page).toHaveURL(/\/produtor\/eventos\/novo$/);

  // Publicar vazio mostra os erros sem sair da página.
  await page.getByRole('button', { name: 'Publicar evento' }).click();
  await expect(page.getByLabel('Título')).toHaveAttribute('aria-invalid', 'true');

  await page.getByLabel('Título').fill(titulo);
  await page.getByLabel('Resumo').fill('Palestras curtas e networking.');
  await page.getByLabel('Descrição').fill('Evento criado pelo teste ponta a ponta.');
  await page.getByLabel('Começa').fill(daquiA(30, 19));
  await page.getByLabel('Termina').fill(daquiA(30, 22));
  await page.getByLabel('Cidade').fill('Fortaleza');
  await page.getByLabel('Preço (R$)').first().fill('25,00');
  await page.getByLabel('Vagas').first().fill('40');
  await page.getByRole('button', { name: /^Lote$/ }).click();
  await page.getByLabel('Preço (R$)').nth(1).fill('35');

  await page.getByRole('button', { name: 'Publicar evento' }).click();
  await expect(page.getByRole('heading', { level: 1, name: titulo })).toBeVisible();
  await expect(page.getByText(/R\$\s?25,00/).first()).toBeVisible();

  await page.goto('/');
  await page.getByPlaceholder(/Buscar/).fill(titulo);
  await expect(page.getByText(titulo)).toBeVisible();
});

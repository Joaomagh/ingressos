import { expect, test } from '@playwright/test';
import { comprar, entrarComoProdutor } from './apoio';

test('cancelar evento estorna o pedido pago e avisa o comprador', async ({ page, request }) => {
  test.setTimeout(90_000);

  // Monta um evento pago pela API do painel.
  const { token } = await (await request.post('/api/auth/demo-produtor')).json();
  const inicio = new Date(Date.now() + 40 * 86_400_000);
  const titulo = `Workshop E2E cancelado ${Date.now()}`;
  const criado = await request.post('/api/produtor/eventos', {
    headers: { Authorization: `Bearer ${token}` },
    data: {
      titulo, resumo: 'Vai ser cancelado.', descricao: 'Evento do teste de cancelamento.', categoria: 'Workshop',
      formato: 'ONLINE', localNome: null, cidade: null, uf: null,
      inicio: inicio.toISOString(), fim: new Date(inicio.getTime() + 3 * 3_600_000).toISOString(), atividades: [],
      tipos: [{ nome: 'Inscrição', descricao: null, limitePorPedido: 2, lotes: [{ nome: 'Lote único', precoCentavos: 5000, quantidade: 10 }] }],
    },
  });
  expect(criado.status()).toBe(201);
  const { id, slug } = await criado.json();

  // Alguém compra e paga.
  await comprar(page, slug, /Inscrição/);
  await expect(page.getByText('Confirmado', { exact: true })).toBeVisible({ timeout: 15_000 });
  const urlDoPedido = page.url();

  // O produtor cancela pelo painel.
  await entrarComoProdutor(page);
  await page.goto(`/produtor/eventos/${id}`);
  await page.getByRole('button', { name: 'Cancelar evento…' }).click();
  const dialogo = page.getByRole('dialog');
  await expect(dialogo.getByRole('button', { name: 'Cancelar e estornar' })).toBeDisabled();
  await dialogo.getByLabel(/Motivo/).fill('Instrutor indisponível na data.');
  await dialogo.getByRole('button', { name: 'Cancelar e estornar' }).click();

  await expect(page.getByRole('heading', { name: 'Evento cancelado' })).toBeVisible();
  await expect(page.getByText('1 de 1 estornos concluídos')).toBeVisible({ timeout: 45_000 });
  await expect(page.getByRole('link', { name: 'Abrir check-in' })).toHaveCount(0);

  // O comprador vê o motivo e o estorno concluído.
  await page.goto(urlDoPedido);
  await expect(page.getByText('Este evento foi cancelado pelo produtor.')).toBeVisible();
  await expect(page.getByText('Instrutor indisponível na data.')).toBeVisible();
  await expect(page.getByText('Cancelado e estornado')).toBeVisible();
});

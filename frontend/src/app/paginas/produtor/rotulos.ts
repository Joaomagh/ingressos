import { SituacaoPedido } from '../../core/modelos';

export const ROTULO_SITUACAO: Record<SituacaoPedido, { texto: string; classe: string }> = {
  AGUARDANDO_PAGAMENTO: { texto: 'Aguardando', classe: 'bg-warn-soft text-warn' },
  CONFIRMADO: { texto: 'Confirmado', classe: 'bg-ok-soft text-ok' },
  RECUSADO: { texto: 'Recusado', classe: 'bg-danger-soft text-danger' },
  EXPIRADO: { texto: 'Expirado', classe: 'bg-surface-2 text-muted' },
  ESTORNO_PENDENTE: { texto: 'Estornando', classe: 'bg-warn-soft text-warn' },
  ESTORNADO: { texto: 'Estornado', classe: 'bg-surface-2 text-muted' },
  CANCELADO: { texto: 'Cancelado', classe: 'bg-surface-2 text-muted' },
};

export function porcentagem(parte: number, total: number): number {
  return total > 0 ? Math.round((parte / total) * 100) : 0;
}

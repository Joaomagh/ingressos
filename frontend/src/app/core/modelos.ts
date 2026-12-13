export type Formato = 'PRESENCIAL' | 'ONLINE' | 'HIBRIDO';

export interface EventoResumo {
  slug: string;
  titulo: string;
  resumo: string;
  categoria: string;
  formato: Formato;
  cidade: string | null;
  uf: string | null;
  inicio: string;
  fim: string;
  produtor: string;
  precoAPartirDeCentavos: number | null;
  gratuito: boolean;
  esgotado: boolean;
}

export interface LoteVigente {
  id: number;
  nome: string;
  precoCentavos: number;
  disponiveis: number;
  ultimasVagas: boolean;
}

export interface TipoIngresso {
  id: number;
  nome: string;
  descricao: string | null;
  limitePorPedido: number;
  loteVigente: LoteVigente | null;
  esgotado: boolean;
}

export interface EventoDetalhe {
  id: number;
  slug: string;
  titulo: string;
  resumo: string;
  descricao: string;
  categoria: string;
  formato: Formato;
  localNome: string | null;
  cidade: string | null;
  uf: string | null;
  inicio: string;
  fim: string;
  produtor: string;
  cancelado: boolean;
  agenda: { inicio: string; titulo: string; palestrante: string | null }[];
  ingressos: TipoIngresso[];
}

export type SituacaoPedido =
  | 'AGUARDANDO_PAGAMENTO'
  | 'CONFIRMADO'
  | 'RECUSADO'
  | 'EXPIRADO'
  | 'ESTORNO_PENDENTE'
  | 'ESTORNADO'
  | 'CANCELADO';

export interface PedidoCriado {
  id: string;
  codigo: string;
  token: string;
  situacao: SituacaoPedido;
}

export interface Ingresso {
  codigo: string;
  titularNome: string;
  situacao: 'VALIDO' | 'UTILIZADO' | 'CANCELADO';
  checkinEm: string | null;
}

export interface PedidoVisao {
  id: string;
  codigo: string;
  situacao: SituacaoPedido;
  motivo: string | null;
  expiraEm: string | null;
  agora: string;
  quantidade: number;
  valorCentavos: number;
  compradorNome: string;
  compradorEmail: string;
  tipoIngresso: string;
  lote: string;
  evento: {
    slug: string;
    titulo: string;
    inicio: string;
    formato: Formato;
    localNome: string | null;
    cidade: string | null;
    uf: string | null;
    cancelado: boolean;
    motivoCancelamento: string | null;
  };
  ingressos: Ingresso[];
}

export interface EventoPainel {
  id: number;
  slug: string;
  titulo: string;
  inicio: string;
  formato: Formato;
  cidade: string | null;
  capacidade: number;
  vendidos: number;
  aguardando: number;
  receitaCentavos: number;
  checkins: number;
  cancelado: boolean;
  estornosPendentes: number;
  estornados: number;
}

export interface PedidoRecente {
  codigo: string;
  comprador: string;
  evento: string;
  quantidade: number;
  valorCentavos: number;
  situacao: SituacaoPedido;
  criadoEm: string;
}

export interface ResumoPainel {
  produtor: string;
  eventos: EventoPainel[];
  pedidosRecentes: PedidoRecente[];
}

export interface LotePainel {
  id: number;
  tipo: string;
  lote: string;
  precoCentavos: number;
  quantidade: number;
  ocupados: number;
  vendidos: number;
}

export interface Participante {
  codigoIngresso: string;
  titular: string;
  compradorEmail: string;
  tipo: string;
  situacao: 'VALIDO' | 'UTILIZADO' | 'CANCELADO';
  checkinEm: string | null;
  codigoPedido: string;
}

export interface DetalheEventoPainel {
  evento: EventoPainel;
  lotes: LotePainel[];
  participantes: Participante[];
}

export interface ResultadoCheckin {
  resultado: 'LIBERADO' | 'JA_UTILIZADO' | 'CANCELADO' | 'NAO_ENCONTRADO';
  titular: string | null;
  tipo: string | null;
  checkinEm: string | null;
  mensagem: string;
}

export interface SessaoProdutor {
  token: string;
  expiraEm: string;
  produtor: string;
}

/** Erro padronizado da API (ProblemDetail). */
export interface ErroApi {
  status: number;
  codigo: string;
  mensagem: string;
  campos?: Record<string, string>;
}

/** Corpo de POST /api/produtor/eventos. Datas em ISO-8601 (UTC). */
export interface NovoEvento {
  titulo: string;
  resumo: string;
  descricao: string;
  categoria: string;
  formato: Formato;
  localNome: string | null;
  cidade: string | null;
  uf: string | null;
  inicio: string;
  fim: string;
  atividades: { inicio: string; titulo: string; palestrante: string | null }[];
  tipos: { nome: string; descricao: string | null; limitePorPedido: number; lotes: { nome: string; precoCentavos: number; quantidade: number }[] }[];
}

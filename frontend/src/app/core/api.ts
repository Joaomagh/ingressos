import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, throwError } from 'rxjs';
import {
  DetalheEventoPainel,
  ErroApi,
  EventoDetalhe,
  EventoResumo,
  NovoEvento,
  PedidoCriado,
  PedidoVisao,
  ResultadoCheckin,
  ResumoPainel,
  SessaoProdutor,
} from './modelos';

export interface NovoPedido {
  tipoIngressoId: number;
  quantidade: number;
  compradorNome: string;
  compradorEmail: string;
}

/** Converte qualquer falha HTTP no formato ErroApi, com mensagem que dá para mostrar ao usuário. */
export function paraErroApi(e: unknown): ErroApi {
  if (e instanceof HttpErrorResponse) {
    if (e.status === 0) {
      return { status: 0, codigo: 'SEM_CONEXAO', mensagem: 'Não foi possível falar com o servidor. Verifique sua conexão.' };
    }
    const corpo = (e.error ?? {}) as { codigo?: string; detail?: string; campos?: Record<string, string> };
    return {
      status: e.status,
      codigo: corpo.codigo ?? `HTTP_${e.status}`,
      mensagem: corpo.detail ?? mensagemPadrao(e.status),
      campos: corpo.campos,
    };
  }
  return { status: -1, codigo: 'DESCONHECIDO', mensagem: 'Algo deu errado. Tente de novo.' };
}

function mensagemPadrao(status: number): string {
  if (status === 401) return 'Sua sessão expirou. Entre de novo.';
  if (status === 403) return 'Você não tem permissão para fazer isso.';
  if (status === 404) return 'Não encontrado.';
  if (status >= 500) return 'O servidor teve um problema. Tente de novo em instantes.';
  return 'Não foi possível concluir. Tente de novo.';
}

@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  private tratar<T>(obs: Observable<T>): Observable<T> {
    return obs.pipe(catchError((e) => throwError(() => paraErroApi(e))));
  }

  eventos(): Observable<EventoResumo[]> {
    return this.tratar(this.http.get<EventoResumo[]>('/api/eventos'));
  }

  evento(slug: string): Observable<EventoDetalhe> {
    return this.tratar(this.http.get<EventoDetalhe>(`/api/eventos/${encodeURIComponent(slug)}`));
  }

  criarPedido(pedido: NovoPedido, chaveIdempotencia: string): Observable<PedidoCriado> {
    const headers = new HttpHeaders({ 'Idempotency-Key': chaveIdempotencia });
    return this.tratar(this.http.post<PedidoCriado>('/api/pedidos', pedido, { headers }));
  }

  pedido(id: string, token: string): Observable<PedidoVisao> {
    const headers = new HttpHeaders({ 'X-Token-Pedido': token });
    return this.tratar(this.http.get<PedidoVisao>(`/api/pedidos/${id}`, { headers }));
  }

  urlEventosPedido(id: string, token: string): string {
    return `/api/pedidos/${id}/eventos?token=${encodeURIComponent(token)}`;
  }

  entrarComoDemo(): Observable<SessaoProdutor> {
    return this.tratar(this.http.post<SessaoProdutor>('/api/auth/demo-produtor', {}));
  }

  resumoPainel(): Observable<ResumoPainel> {
    return this.tratar(this.http.get<ResumoPainel>('/api/produtor/resumo'));
  }

  eventoPainel(id: number): Observable<DetalheEventoPainel> {
    return this.tratar(this.http.get<DetalheEventoPainel>(`/api/produtor/eventos/${id}`));
  }

  checkin(eventoId: number, codigo: string): Observable<ResultadoCheckin> {
    return this.tratar(this.http.post<ResultadoCheckin>(`/api/produtor/eventos/${eventoId}/checkin`, { codigo }));
  }

  cancelarEvento(id: number, motivo: string): Observable<{ estornosAgendados: number; pedidosCancelados: number }> {
    return this.tratar(this.http.post<{ estornosAgendados: number; pedidosCancelados: number }>(`/api/produtor/eventos/${id}/cancelar`, { motivo }));
  }

  criarEvento(evento: NovoEvento): Observable<{ id: number; slug: string }> {
    return this.tratar(this.http.post<{ id: number; slug: string }>('/api/produtor/eventos', evento));
  }
}

import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  NgZone,
  computed,
  effect,
  inject,
  input,
  signal,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import QRCode from 'qrcode';
import { Api } from '../../core/api';
import { contagem, dinheiro, onde, quando } from '../../core/formatos';
import { ErroApi, PedidoVisao, SituacaoPedido } from '../../core/modelos';
import { EstadoVazio } from '../../shared/estado-vazio';
import { Icone } from '../../shared/icone';

type EstadoPasso = 'feito' | 'atual' | 'falhou' | 'pendente';

interface Passo {
  titulo: string;
  detalhe: string;
  estado: EstadoPasso;
}

const FINAIS: SituacaoPedido[] = ['CONFIRMADO', 'RECUSADO', 'EXPIRADO', 'ESTORNADO', 'CANCELADO'];

@Component({
  selector: 'app-pedido',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, EstadoVazio, Icone],
  templateUrl: './pedido.html',
})
export class PedidoPagina {
  private readonly api = inject(Api);
  private readonly destroy = inject(DestroyRef);
  private readonly zone = inject(NgZone);

  readonly id = input.required<string>();
  readonly token = input<string>('');

  protected readonly pedido = signal<PedidoVisao | null>(null);
  protected readonly erro = signal<ErroApi | null>(null);
  protected readonly aoVivo = signal(false);
  protected readonly qrs = signal<Record<string, string>>({});

  /** Diferença entre o relógio do servidor e o do navegador, para a contagem não mentir. */
  private desvio = 0;
  private readonly agora = signal(Date.now());
  private fonte: EventSource | null = null;
  private polling: ReturnType<typeof setInterval> | null = null;

  protected readonly segundosRestantes = computed(() => {
    const p = this.pedido();
    if (!p?.expiraEm || p.situacao !== 'AGUARDANDO_PAGAMENTO') return null;
    return Math.max(0, (new Date(p.expiraEm).getTime() - (this.agora() + this.desvio)) / 1000);
  });

  protected readonly passos = computed<Passo[]>(() => {
    const p = this.pedido();
    if (!p) return [];
    const s = p.situacao;
    const pago = p.valorCentavos > 0;
    const passos: Passo[] = [{ titulo: 'Pedido criado', detalhe: `Código ${p.codigo}`, estado: 'feito' }];
    if (pago) {
      passos.push({
        titulo: 'Pagamento',
        detalhe:
          s === 'AGUARDANDO_PAGAMENTO' ? 'Aguardando a decisão do CredPay…'
          : s === 'RECUSADO' ? 'Recusado pelo CredPay'
          : s === 'EXPIRADO' ? 'O prazo da reserva acabou'
          : s === 'CANCELADO' ? 'Não concluído: o evento foi cancelado'
          : (s === 'ESTORNO_PENDENTE' || s === 'ESTORNADO') && !p.evento.cancelado ? 'Aprovado fora do prazo'
          : `Aprovado · ${dinheiro(p.valorCentavos)}`,
        estado:
          s === 'AGUARDANDO_PAGAMENTO' ? 'atual'
          : s === 'RECUSADO' || s === 'EXPIRADO' || s === 'CANCELADO' ? 'falhou'
          : 'feito',
      });
    }
    if (s === 'ESTORNO_PENDENTE' || s === 'ESTORNADO') {
      passos.push({
        titulo: 'Estorno',
        detalhe: s === 'ESTORNADO' ? 'Valor devolvido integralmente' : p.evento.cancelado ? 'Evento cancelado: devolvendo o valor…' : 'Devolvendo o valor…',
        estado: s === 'ESTORNADO' ? 'feito' : 'atual',
      });
    } else {
      passos.push({
        titulo: 'Ingressos emitidos',
        detalhe:
          s === 'CONFIRMADO' ? `${p.quantidade} ${p.quantidade === 1 ? 'ingresso' : 'ingressos'} com QR code`
          : s === 'CANCELADO' ? 'Ingressos cancelados junto com o evento'
          : 'Assim que o pagamento for aprovado',
        estado: s === 'CONFIRMADO' ? 'feito' : s === 'RECUSADO' || s === 'EXPIRADO' || s === 'CANCELADO' ? 'falhou' : 'pendente',
      });
    }
    return passos;
  });

  protected readonly fmt = { contagem, dinheiro, onde, quando };

  constructor() {
    const relogio = setInterval(() => this.agora.set(Date.now()), 1000);
    this.destroy.onDestroy(() => {
      clearInterval(relogio);
      this.parar();
    });

    effect(() => {
      const id = this.id();
      const token = this.token();
      this.parar();
      this.pedido.set(null);
      this.erro.set(null);
      if (!token) {
        this.erro.set({ status: 404, codigo: 'SEM_TOKEN', mensagem: 'Use o link completo que você recebeu ao comprar.' });
        return;
      }
      this.api.pedido(id, token).subscribe({
        next: (p) => {
          this.atualizar(p);
          if (!FINAIS.includes(p.situacao)) this.acompanhar(id, token);
        },
        error: (e: ErroApi) => this.erro.set(e),
      });
    });
  }

  private atualizar(p: PedidoVisao): void {
    this.desvio = new Date(p.agora).getTime() - Date.now();
    this.pedido.set(p);
    if (FINAIS.includes(p.situacao)) this.parar();
    for (const ingresso of p.ingressos) {
      if (this.qrs()[ingresso.codigo]) continue;
      QRCode.toDataURL(ingresso.codigo, { width: 360, margin: 1, errorCorrectionLevel: 'M' }).then((url) =>
        this.qrs.update((m) => ({ ...m, [ingresso.codigo]: url })),
      );
    }
  }

  /** SSE com polling de reserva caso a conexão ao vivo caia. */
  private acompanhar(id: string, token: string): void {
    if (typeof EventSource !== 'undefined') {
      this.fonte = new EventSource(this.api.urlEventosPedido(id, token));
      this.fonte.addEventListener('pedido', (ev) => {
        this.zone.run(() => {
          this.aoVivo.set(true);
          this.atualizar(JSON.parse((ev as MessageEvent).data) as PedidoVisao);
        });
      });
      this.fonte.onerror = () => {
        this.zone.run(() => this.aoVivo.set(false));
        this.fonte?.close();
        this.fonte = null;
        this.iniciarPolling(id, token);
      };
    } else {
      this.iniciarPolling(id, token);
    }
  }

  private iniciarPolling(id: string, token: string): void {
    if (this.polling) return;
    this.polling = setInterval(() => {
      this.api.pedido(id, token).subscribe({ next: (p) => this.atualizar(p) });
    }, 3000);
  }

  private parar(): void {
    this.fonte?.close();
    this.fonte = null;
    if (this.polling) clearInterval(this.polling);
    this.polling = null;
  }
}

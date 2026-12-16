import { ChangeDetectionStrategy, Component, computed, inject, input, numberAttribute, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { Api } from '../../core/api';
import { dinheiro, quando } from '../../core/formatos';
import { ErroApi } from '../../core/modelos';
import { Toasts } from '../../core/toasts';
import { EstadoVazio } from '../../shared/estado-vazio';
import { Icone } from '../../shared/icone';

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

@Component({
  selector: 'app-checkout',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, EstadoVazio, Icone],
  templateUrl: './checkout.html',
})
export class Checkout {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly toasts = inject(Toasts);

  readonly slug = input.required<string>();
  readonly tipo = input(0, { transform: numberAttribute });
  readonly qtd = input(1, { transform: numberAttribute });

  /** Uma chave por tela de checkout: cliques repetidos em "Confirmar" viram o mesmo pedido. */
  private readonly chaveIdempotencia = crypto.randomUUID();

  protected readonly evento = rxResource({
    params: () => this.slug(),
    stream: ({ params }) => this.api.evento(params),
  });
  protected readonly tipoIngresso = computed(() => this.evento.value()?.ingressos.find((t) => t.id === this.tipo()) ?? null);
  protected readonly total = computed(() => (this.tipoIngresso()?.loteVigente?.precoCentavos ?? 0) * this.qtd());
  protected readonly gratuito = computed(() => this.total() === 0);

  protected readonly nome = signal('');
  protected readonly email = signal('');
  protected readonly tentouEnviar = signal(false);
  protected readonly enviando = signal(false);
  protected readonly errosServidor = signal<Record<string, string>>({});
  protected readonly erroGeral = signal<string | null>(null);

  protected readonly erroNome = computed(
    () => this.errosServidor()['compradorNome'] ?? (this.nome().trim().length < 2 ? 'Informe seu nome.' : null),
  );
  protected readonly erroEmail = computed(
    () => this.errosServidor()['compradorEmail'] ?? (!EMAIL.test(this.email().trim()) ? 'Informe um e-mail válido.' : null),
  );

  protected readonly fmt = { dinheiro, quando };

  protected enviar(evento: SubmitEvent): void {
    evento.preventDefault();
    this.tentouEnviar.set(true);
    this.errosServidor.set({});
    this.erroGeral.set(null);
    if (this.erroNome() || this.erroEmail() || this.enviando()) return;

    this.enviando.set(true);
    this.api
      .criarPedido(
        { tipoIngressoId: this.tipo(), quantidade: this.qtd(), compradorNome: this.nome(), compradorEmail: this.email() },
        this.chaveIdempotencia,
      )
      .subscribe({
        next: (pedido) => {
          guardarPedido(pedido.id, pedido.token);
          this.toasts.sucesso(this.gratuito() ? 'Inscrição confirmada!' : 'Pedido criado. Processando pagamento…');
          this.router.navigate(['/pedidos', pedido.id], { queryParams: { token: pedido.token } });
        },
        error: (e: ErroApi) => {
          this.enviando.set(false);
          if (e.campos) this.errosServidor.set(e.campos);
          this.erroGeral.set(e.mensagem);
        },
      });
  }
}

/** Guarda o link dos pedidos neste navegador para o comprador voltar depois. */
export function guardarPedido(id: string, token: string): void {
  try {
    const chave = 'ingressos.meus-pedidos';
    const lista = JSON.parse(localStorage.getItem(chave) ?? '[]') as { id: string; token: string }[];
    localStorage.setItem(chave, JSON.stringify([{ id, token }, ...lista.filter((p) => p.id !== id)].slice(0, 20)));
  } catch {
    /* armazenamento indisponível: segue sem guardar */
  }
}

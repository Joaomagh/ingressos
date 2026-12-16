import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';
import { Api } from '../../core/api';
import { dinheiro, horario, onde, precoOuGratis, quando, rotuloFormato } from '../../core/formatos';
import { ErroApi, TipoIngresso } from '../../core/modelos';
import { CapaEvento } from '../../shared/capa-evento';
import { EstadoVazio } from '../../shared/estado-vazio';
import { Icone } from '../../shared/icone';

@Component({
  selector: 'app-evento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, CapaEvento, EstadoVazio, Icone],
  templateUrl: './evento.html',
})
export class EventoPagina {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly titulo = inject(Title);

  readonly slug = input.required<string>();

  protected readonly evento = rxResource({
    params: () => this.slug(),
    stream: ({ params }) => this.api.evento(params),
  });
  protected readonly erro = computed(() => this.evento.error() as ErroApi | undefined);

  protected readonly tipoId = signal<number | null>(null);
  protected readonly quantidade = signal(1);

  protected readonly tipo = computed<TipoIngresso | null>(() => {
    const e = this.evento.value();
    if (!e) return null;
    return e.ingressos.find((t) => t.id === this.tipoId()) ?? null;
  });
  protected readonly total = computed(() => (this.tipo()?.loteVigente?.precoCentavos ?? 0) * this.quantidade());
  protected readonly maximo = computed(() => {
    const t = this.tipo();
    return t?.loteVigente ? Math.min(t.limitePorPedido, t.loteVigente.disponiveis) : 1;
  });

  protected readonly fmt = { dinheiro, horario, onde, precoOuGratis, quando, rotuloFormato };

  constructor() {
    effect(() => {
      const e = this.evento.value();
      if (!e) return;
      this.titulo.setTitle(`${e.titulo} · ingressos.dev`);
      if (this.tipoId() === null) {
        const primeiroDisponivel = e.ingressos.find((t) => !t.esgotado);
        this.tipoId.set(primeiroDisponivel?.id ?? null);
      }
    });
  }

  protected escolher(t: TipoIngresso): void {
    if (t.esgotado) return;
    this.tipoId.set(t.id);
    this.quantidade.set(1);
  }

  protected alterarQuantidade(delta: number): void {
    this.quantidade.update((q) => Math.min(this.maximo(), Math.max(1, q + delta)));
  }

  protected continuar(): void {
    const t = this.tipo();
    if (!t) return;
    this.router.navigate(['/eventos', this.slug(), 'checkout'], {
      queryParams: { tipo: t.id, qtd: this.quantidade() },
    });
  }
}

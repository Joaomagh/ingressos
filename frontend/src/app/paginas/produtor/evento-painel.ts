import { ChangeDetectionStrategy, Component, computed, inject, input, numberAttribute, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Api } from '../../core/api';
import { dinheiro, horario, quando } from '../../core/formatos';
import { ErroApi } from '../../core/modelos';
import { EstadoVazio } from '../../shared/estado-vazio';
import { Icone } from '../../shared/icone';
import { porcentagem } from './rotulos';

@Component({
  selector: 'app-evento-painel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, EstadoVazio, Icone],
  template: `
    <div class="container-app py-8">
      <a routerLink="/produtor" class="btn-fantasma -ml-3 mb-4"><app-icone nome="voltar" [tamanho]="16" /> Painel</a>
      @if (detalhe.error()) {
        <app-estado-vazio icone="alerta" titulo="Evento não encontrado" [texto]="erroMsg()" />
      } @else if (detalhe.value(); as d) {
        <div class="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h1 class="text-2xl font-bold tracking-tight text-ink sm:text-3xl">{{ d.evento.titulo }}</h1>
            <p class="text-muted first-letter:uppercase">{{ fmt.quando(d.evento.inicio) }}</p>
          </div>
          <a [routerLink]="['/produtor/eventos', d.evento.id, 'checkin']" class="btn-primario">
            <app-icone nome="qr" [tamanho]="16" /> Abrir check-in
          </a>
        </div>

        <section class="mt-6">
          <h2 class="text-lg font-semibold text-ink">Lotes</h2>
          <ul class="mt-3 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            @for (l of d.lotes; track l.id) {
              <li class="card p-4">
                <div class="flex items-start justify-between gap-2">
                  <div>
                    <p class="font-semibold text-ink">{{ l.tipo }}</p>
                    <p class="text-xs text-muted">{{ l.lote }} · {{ l.precoCentavos === 0 ? 'Gratuito' : fmt.dinheiro(l.precoCentavos) }}</p>
                  </div>
                  @if (l.ocupados >= l.quantidade) { <span class="selo bg-danger-soft text-danger">Esgotado</span> }
                </div>
                <div class="mt-3 flex h-2 overflow-hidden rounded-full bg-surface-2" role="img"
                  [attr.aria-label]="l.vendidos + ' vendidos e ' + (l.ocupados - l.vendidos) + ' reservados de ' + l.quantidade">
                  <div class="bg-brand" [style.width.%]="pct(l.vendidos, l.quantidade)"></div>
                  <div class="bg-warn" [style.width.%]="pct(l.ocupados - l.vendidos, l.quantidade)"></div>
                </div>
                <p class="mt-2 text-xs text-muted tabular-nums">
                  {{ l.vendidos }} vendidos
                  @if (l.ocupados > l.vendidos) { · {{ l.ocupados - l.vendidos }} reservados }
                  · {{ l.quantidade }} no total
                </p>
              </li>
            }
          </ul>
        </section>

        <section class="mt-8">
          <div class="flex flex-wrap items-center justify-between gap-3">
            <h2 class="text-lg font-semibold text-ink">Participantes <span class="text-muted">({{ d.participantes.length }})</span></h2>
            <label class="relative w-full sm:w-72">
              <span class="sr-only">Buscar participante</span>
              <span class="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-muted"><app-icone nome="busca" [tamanho]="16" /></span>
              <input class="campo pl-9" type="search" placeholder="Nome, e-mail ou código" (input)="busca.set($any($event.target).value)" />
            </label>
          </div>
          @if (participantes().length === 0) {
            <div class="mt-3"><app-estado-vazio icone="pessoas" titulo="Ninguém por aqui ainda"
              texto="Os participantes aparecem assim que um pedido é confirmado." /></div>
          } @else {
            <div class="card mt-3 overflow-x-auto">
              <table class="w-full min-w-[600px] text-sm">
                <thead class="border-b border-line text-left text-xs tracking-wide text-muted uppercase">
                  <tr>
                    <th class="px-4 py-3 font-semibold">Participante</th>
                    <th class="px-4 py-3 font-semibold">Ingresso</th>
                    <th class="px-4 py-3 font-semibold">Situação</th>
                  </tr>
                </thead>
                <tbody>
                  @for (p of participantes(); track p.codigoIngresso) {
                    <tr class="border-b border-line last:border-0">
                      <td class="px-4 py-3"><p class="font-medium text-ink">{{ p.titular }}</p><p class="text-xs text-muted">{{ p.compradorEmail }}</p></td>
                      <td class="px-4 py-3"><p class="text-ink">{{ p.tipo }}</p><p class="font-mono text-xs text-muted">{{ p.codigoIngresso }}</p></td>
                      <td class="px-4 py-3">
                        @switch (p.situacao) {
                          @case ('UTILIZADO') { <span class="selo bg-ok-soft text-ok">Entrou {{ p.checkinEm ? fmt.horario(p.checkinEm) : '' }}</span> }
                          @case ('CANCELADO') { <span class="selo bg-danger-soft text-danger">Cancelado</span> }
                          @default { <span class="selo bg-surface-2 text-muted">Ainda não entrou</span> }
                        }
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </section>
      } @else {
        <div class="skeleton h-10 w-2/3" aria-busy="true"></div>
        <div class="skeleton mt-6 h-40 rounded-(--radius-card)"></div>
      }
    </div>
  `,
})
export class EventoPainelPagina {
  private readonly api = inject(Api);
  readonly id = input.required({ transform: numberAttribute });

  protected readonly detalhe = rxResource({ params: () => this.id(), stream: ({ params }) => this.api.eventoPainel(params) });
  protected readonly erroMsg = computed(() => (this.detalhe.error() as ErroApi | undefined)?.mensagem ?? '');
  protected readonly busca = signal('');
  protected readonly participantes = computed(() => {
    const termo = this.busca().trim().toLowerCase();
    const lista = this.detalhe.value()?.participantes ?? [];
    return termo
      ? lista.filter((p) => [p.titular, p.compradorEmail, p.codigoIngresso, p.codigoPedido].some((t) => t.toLowerCase().includes(termo)))
      : lista;
  });
  protected readonly pct = porcentagem;
  protected readonly fmt = { dinheiro, horario, quando };
}

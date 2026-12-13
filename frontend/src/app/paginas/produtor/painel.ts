import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { Api } from '../../core/api';
import { dia, dinheiro, horario, onde } from '../../core/formatos';
import { ErroApi } from '../../core/modelos';
import { Sessao } from '../../core/sessao';
import { EstadoVazio } from '../../shared/estado-vazio';
import { Icone } from '../../shared/icone';
import { ROTULO_SITUACAO, porcentagem } from './rotulos';

@Component({
  selector: 'app-painel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, EstadoVazio, Icone],
  template: `
    <div class="container-app py-8">
      <div class="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p class="text-sm text-muted">Painel do produtor</p>
          <h1 class="text-2xl font-bold tracking-tight text-ink sm:text-3xl">{{ resumo.value()?.produtor ?? sessao.produtor() }}</h1>
        </div>
        <div class="flex gap-2">
          <a routerLink="/produtor/eventos/novo" class="btn-primario"><app-icone nome="mais" [tamanho]="16" /> Novo evento</a>
          <button class="btn-secundario" (click)="resumo.reload()" [disabled]="resumo.isLoading()">Atualizar</button>
          <button class="btn-fantasma" (click)="sair()"><app-icone nome="sair" [tamanho]="16" /> Sair</button>
        </div>
      </div>

      @if (resumo.error()) {
        <div class="mt-8">
          <app-estado-vazio icone="alerta" titulo="Não deu para carregar o painel" [texto]="erroMsg()">
            <button class="btn-primario" (click)="resumo.reload()">Tentar de novo</button>
          </app-estado-vazio>
        </div>
      } @else if (resumo.value(); as r) {
        <section class="mt-6 grid grid-cols-2 gap-3 lg:grid-cols-4" aria-label="Indicadores">
          @for (k of kpis(); track k.rotulo) {
            <div class="card animate-entrar p-4">
              <p class="flex items-center gap-1.5 text-xs font-semibold tracking-wide text-muted uppercase">
                <app-icone [nome]="k.icone" [tamanho]="14" /> {{ k.rotulo }}
              </p>
              <p class="mt-2 text-2xl font-bold text-ink tabular-nums sm:text-3xl">{{ k.valor }}</p>
              <p class="text-xs text-muted">{{ k.detalhe }}</p>
            </div>
          }
        </section>

        <section class="mt-8">
          <h2 class="text-lg font-semibold text-ink">Eventos</h2>
          @if (r.eventos.length === 0) {
            <div class="mt-3"><app-estado-vazio titulo="Nenhum evento ainda" texto="Quando você publicar um evento, ele aparece aqui." /></div>
          } @else {
            <div class="card mt-3 overflow-x-auto">
              <table class="w-full min-w-[640px] text-sm">
                <thead class="border-b border-line text-left text-xs tracking-wide text-muted uppercase">
                  <tr>
                    <th class="px-4 py-3 font-semibold">Evento</th>
                    <th class="px-4 py-3 font-semibold">Ocupação</th>
                    <th class="px-4 py-3 text-right font-semibold">Receita</th>
                    <th class="px-4 py-3 text-right font-semibold">Check-ins</th>
                    <th class="px-4 py-3"><span class="sr-only">Ações</span></th>
                  </tr>
                </thead>
                <tbody>
                  @for (e of r.eventos; track e.id) {
                    <tr class="border-b border-line last:border-0 hover:bg-surface-2/60">
                      <td class="px-4 py-3">
                        <a [routerLink]="['/produtor/eventos', e.id]" class="font-semibold text-ink hover:text-brand">{{ e.titulo }}</a>
                        @if (e.cancelado) { <span class="selo ml-2 bg-danger-soft text-danger">Cancelado</span> }
                        <p class="text-xs text-muted">{{ fmt.dia(e.inicio) }} · {{ fmt.horario(e.inicio) }} · {{ fmt.onde(e) }}</p>
                      </td>
                      <td class="px-4 py-3">
                        <div class="flex items-center gap-2">
                          <div class="h-2 w-28 overflow-hidden rounded-full bg-surface-2" role="progressbar"
                            [attr.aria-valuenow]="pct(e.vendidos, e.capacidade)" aria-valuemin="0" aria-valuemax="100"
                            [attr.aria-label]="'Ocupação de ' + e.titulo">
                            <div class="h-full rounded-full bg-brand" [style.width.%]="pct(e.vendidos, e.capacidade)"></div>
                          </div>
                          <span class="text-xs text-muted tabular-nums">{{ e.vendidos }}/{{ e.capacidade }}</span>
                        </div>
                        @if (e.aguardando) { <p class="mt-1 text-xs text-warn">{{ e.aguardando }} aguardando pagamento</p> }
                      </td>
                      <td class="px-4 py-3 text-right font-medium text-ink tabular-nums">{{ fmt.dinheiro(e.receitaCentavos) }}</td>
                      <td class="px-4 py-3 text-right text-ink tabular-nums">{{ e.checkins }}</td>
                      <td class="px-4 py-3 text-right">
                        <a [routerLink]="['/produtor/eventos', e.id, 'checkin']" class="btn-secundario min-h-9 px-3 text-xs">
                          <app-icone nome="qr" [tamanho]="14" /> Check-in
                        </a>
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </section>

        <section class="mt-8">
          <h2 class="text-lg font-semibold text-ink">Pedidos recentes</h2>
          @if (r.pedidosRecentes.length === 0) {
            <div class="mt-3"><app-estado-vazio icone="ingresso" titulo="Nenhum pedido ainda"
              texto="Faça uma compra na vitrine para ver o pedido aparecer aqui.">
              <a routerLink="/" class="btn-primario">Abrir a vitrine</a>
            </app-estado-vazio></div>
          } @else {
            <ul class="card mt-3 divide-y divide-line">
              @for (p of r.pedidosRecentes; track p.codigo) {
                <li class="flex flex-wrap items-center gap-x-4 gap-y-1 px-4 py-3 text-sm">
                  <span class="font-mono text-xs text-muted">{{ p.codigo }}</span>
                  <span class="min-w-0 flex-1 truncate text-ink">{{ p.comprador }} <span class="text-muted">· {{ p.evento }}</span></span>
                  <span class="text-ink tabular-nums">{{ p.valorCentavos === 0 ? 'Gratuito' : fmt.dinheiro(p.valorCentavos) }}</span>
                  <span class="selo" [class]="rotulo[p.situacao].classe">{{ rotulo[p.situacao].texto }}</span>
                </li>
              }
            </ul>
          }
        </section>
      } @else {
        <div class="mt-6 grid grid-cols-2 gap-3 lg:grid-cols-4" aria-busy="true">
          @for (i of [1, 2, 3, 4]; track i) { <div class="skeleton h-28 rounded-(--radius-card)"></div> }
        </div>
        <div class="skeleton mt-8 h-64 rounded-(--radius-card)"></div>
      }
    </div>
  `,
})
export class Painel {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  protected readonly sessao = inject(Sessao);

  protected readonly resumo = rxResource({ stream: () => this.api.resumoPainel() });
  protected readonly erroMsg = computed(() => (this.resumo.error() as ErroApi | undefined)?.mensagem ?? '');
  protected readonly rotulo = ROTULO_SITUACAO;
  protected readonly pct = porcentagem;
  protected readonly fmt = { dia, dinheiro, horario, onde };

  protected readonly kpis = computed(() => {
    // Eventos cancelados não contam como venda nem receita.
    const eventos = (this.resumo.value()?.eventos ?? []).filter((e) => !e.cancelado);
    const soma = (f: (e: (typeof eventos)[number]) => number) => eventos.reduce((t, e) => t + f(e), 0);
    const vendidos = soma((e) => e.vendidos);
    const capacidade = soma((e) => e.capacidade);
    return [
      { rotulo: 'Ingressos vendidos', valor: vendidos.toLocaleString('pt-BR'), detalhe: `${porcentagem(vendidos, capacidade)}% da capacidade`, icone: 'ingresso' },
      { rotulo: 'Receita (demo)', valor: dinheiro(soma((e) => e.receitaCentavos)), detalhe: 'vagas vendidas × preço do lote', icone: 'grafico' },
      { rotulo: 'Aguardando', valor: soma((e) => e.aguardando).toLocaleString('pt-BR'), detalhe: 'vagas reservadas agora', icone: 'relogio' },
      { rotulo: 'Check-ins', valor: soma((e) => e.checkins).toLocaleString('pt-BR'), detalhe: `${eventos.length} eventos`, icone: 'qr' },
    ];
  });

  protected sair(): void {
    this.sessao.sair();
    this.router.navigate(['/']);
  }
}

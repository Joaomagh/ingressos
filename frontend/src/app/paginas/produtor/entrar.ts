import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Api } from '../../core/api';
import { ErroApi } from '../../core/modelos';
import { Sessao } from '../../core/sessao';
import { Toasts } from '../../core/toasts';
import { Icone } from '../../shared/icone';

@Component({
  selector: 'app-entrar-produtor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icone],
  template: `
    <div class="container-app grid max-w-5xl items-center gap-10 py-12 md:grid-cols-2">
      <div class="animate-entrar">
        <p class="selo mb-4 bg-brand-soft text-brand"><app-icone nome="grafico" [tamanho]="14" /> Área do produtor</p>
        <h1 class="text-3xl font-bold tracking-tight text-ink sm:text-4xl">Acompanhe vendas e faça o check-in pelo celular.</h1>
        <ul class="mt-6 space-y-3 text-muted">
          <li class="flex gap-3"><span class="text-ok"><app-icone nome="check" /></span> Vendas, receita e ocupação por lote em tempo real</li>
          <li class="flex gap-3"><span class="text-ok"><app-icone nome="check" /></span> Lista de participantes com busca</li>
          <li class="flex gap-3"><span class="text-ok"><app-icone nome="check" /></span> Leitura de QR na portaria: cada ingresso entra uma vez</li>
        </ul>
      </div>
      <div class="card p-6">
        <h2 class="text-lg font-semibold text-ink">Entrar na demonstração</h2>
        <p class="mt-1 text-sm text-muted">
          Sem cadastro: você entra como <strong class="text-ink">Coletivo Byte Nordeste</strong>, um produtor fictício com eventos de exemplo.
        </p>
        @if (erro(); as e) { <p class="mt-4 rounded-lg bg-danger-soft p-3 text-sm text-danger" role="alert">{{ e }}</p> }
        <button class="btn-primario mt-6 w-full text-base" (click)="entrar()" [disabled]="entrando()">
          @if (entrando()) {
            <span class="h-4 w-4 animate-spin rounded-full border-2 border-current border-t-transparent"></span> Entrando…
          } @else {
            Entrar como produtor demo <app-icone nome="seta" [tamanho]="16" />
          }
        </button>
        <p class="mt-3 text-center text-xs text-muted">A sessão dura 8 horas e fica só nesta aba.</p>
      </div>
    </div>
  `,
})
export class EntrarProdutor {
  private readonly api = inject(Api);
  private readonly sessao = inject(Sessao);
  private readonly router = inject(Router);
  private readonly toasts = inject(Toasts);

  protected readonly entrando = signal(false);
  protected readonly erro = signal<string | null>(null);

  protected entrar(): void {
    this.entrando.set(true);
    this.erro.set(null);
    this.api.entrarComoDemo().subscribe({
      next: (s) => {
        this.sessao.entrar(s);
        this.toasts.sucesso(`Bem-vindo, ${s.produtor}!`);
        this.router.navigate(['/produtor']);
      },
      error: (e: ErroApi) => {
        this.entrando.set(false);
        this.erro.set(e.mensagem);
      },
    });
  }
}

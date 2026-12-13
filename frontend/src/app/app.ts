import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Sessao } from './core/sessao';
import { TemaService } from './core/tema';
import { Icone } from './shared/icone';
import { Toaster } from './shared/toaster';

@Component({
  selector: 'app-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Icone, Toaster],
  template: `
    <a href="#conteudo" class="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-50 btn-primario">
      Pular para o conteúdo
    </a>
    <div class="border-b border-line bg-warn-soft text-warn">
      <p class="container-app flex items-center justify-center gap-2 py-1.5 text-center text-xs font-medium">
        <app-icone nome="alerta" [tamanho]="14" />
        Modo demonstração: pagamentos fictícios via CredPay. Nenhum valor é cobrado.
      </p>
    </div>
    <header class="sticky top-0 z-40 border-b border-line bg-bg/85 backdrop-blur">
      <nav class="container-app flex h-16 items-center gap-2" aria-label="Principal">
        <a routerLink="/" class="mr-auto flex items-center gap-2 text-lg font-bold tracking-tight text-ink">
          <span class="grid h-8 w-8 place-items-center rounded-lg bg-brand text-brand-ink">
            <app-icone nome="ingresso" [tamanho]="18" />
          </span>
          ingressos<span class="text-brand">.dev</span>
        </a>
        <a routerLink="/" [routerLinkActiveOptions]="{ exact: true }" routerLinkActive="!text-ink bg-surface-2"
          class="btn-fantasma hidden sm:inline-flex">Eventos</a>
        <a routerLink="/produtor" routerLinkActive="!text-ink bg-surface-2" class="btn-fantasma">
          <app-icone nome="grafico" [tamanho]="16" />
          <span class="hidden sm:inline">{{ sessao.ativa() ? 'Painel' : 'Sou produtor' }}</span>
        </a>
        <button class="btn-fantasma w-11 px-0" (click)="tema.alternar()"
          [attr.aria-label]="tema.tema() === 'escuro' ? 'Usar tema claro' : 'Usar tema escuro'">
          <app-icone [nome]="tema.tema() === 'escuro' ? 'sol' : 'lua'" />
        </button>
      </nav>
    </header>
    <main id="conteudo" class="pb-16">
      <router-outlet />
    </main>
    <footer class="border-t border-line py-8 text-center text-xs text-muted">
      <p>Projeto de portfólio. Eventos, pessoas e pagamentos são fictícios.</p>
    </footer>
    <app-toaster />
  `,
})
export class App {
  protected readonly tema = inject(TemaService);
  protected readonly sessao = inject(Sessao);
}

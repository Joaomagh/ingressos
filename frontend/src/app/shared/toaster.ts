import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Toasts } from '../core/toasts';
import { Icone } from './icone';

@Component({
  selector: 'app-toaster',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icone],
  template: `
    <div class="pointer-events-none fixed inset-x-0 bottom-4 z-50 flex flex-col items-center gap-2 px-4 sm:items-end sm:pr-6"
      aria-live="polite">
      @for (t of toasts.lista(); track t.id) {
        <div class="card pointer-events-auto flex w-full max-w-sm animate-entrar items-start gap-3 p-3 text-sm" role="status">
          <span class="mt-0.5" [class]="t.tipo === 'erro' ? 'text-danger' : t.tipo === 'sucesso' ? 'text-ok' : 'text-brand'">
            <app-icone [nome]="t.tipo === 'erro' ? 'alerta' : t.tipo === 'sucesso' ? 'check' : 'raio'" />
          </span>
          <p class="flex-1 text-ink">{{ t.texto }}</p>
          <button class="text-muted hover:text-ink" (click)="toasts.fechar(t.id)" aria-label="Fechar aviso">
            <app-icone nome="x" [tamanho]="16" />
          </button>
        </div>
      }
    </div>
  `,
})
export class Toaster {
  protected readonly toasts = inject(Toasts);
}

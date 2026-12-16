import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { Icone } from './icone';

@Component({
  selector: 'app-estado-vazio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icone],
  template: `
    <div class="card flex flex-col items-center px-6 py-12 text-center">
      <div class="mb-4 grid h-14 w-14 place-items-center rounded-2xl bg-brand-soft text-brand">
        <app-icone [nome]="icone()" [tamanho]="26" />
      </div>
      <h2 class="text-lg font-semibold text-ink">{{ titulo() }}</h2>
      <p class="mt-1 max-w-md text-sm text-muted">{{ texto() }}</p>
      <div class="mt-5"><ng-content /></div>
    </div>
  `,
})
export class EstadoVazio {
  readonly titulo = input.required<string>();
  readonly texto = input('');
  readonly icone = input('ingresso');
}

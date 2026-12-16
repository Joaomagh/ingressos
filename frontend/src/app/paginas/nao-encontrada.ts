import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { EstadoVazio } from '../shared/estado-vazio';

@Component({
  selector: 'app-nao-encontrada',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, EstadoVazio],
  template: `
    <div class="container-app max-w-xl py-16">
      <app-estado-vazio icone="busca" titulo="Página não encontrada" texto="O endereço pode estar errado ou a página mudou de lugar.">
        <a routerLink="/" class="btn-primario">Ver eventos</a>
      </app-estado-vazio>
    </div>
  `,
})
export class NaoEncontrada {}

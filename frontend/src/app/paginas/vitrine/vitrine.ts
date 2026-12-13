import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api } from '../../core/api';
import { dia, horario, onde, precoOuGratis, rotuloFormato } from '../../core/formatos';
import { ErroApi, EventoResumo } from '../../core/modelos';
import { CapaEvento } from '../../shared/capa-evento';
import { EstadoVazio } from '../../shared/estado-vazio';
import { Icone } from '../../shared/icone';

type Filtro = 'todos' | 'presencial' | 'online' | 'gratuitos';

@Component({
  selector: 'app-vitrine',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, CapaEvento, EstadoVazio, Icone],
  templateUrl: './vitrine.html',
})
export class Vitrine {
  private readonly api = inject(Api);

  protected readonly eventos = signal<EventoResumo[] | null>(null);
  protected readonly erro = signal<ErroApi | null>(null);
  protected readonly filtro = signal<Filtro>('todos');
  protected readonly busca = signal('');

  protected readonly filtros: { id: Filtro; rotulo: string }[] = [
    { id: 'todos', rotulo: 'Todos' },
    { id: 'presencial', rotulo: 'Presenciais' },
    { id: 'online', rotulo: 'Online' },
    { id: 'gratuitos', rotulo: 'Gratuitos' },
  ];

  protected readonly visiveis = computed(() => {
    const termo = this.busca().trim().toLowerCase();
    return (this.eventos() ?? []).filter((e) => {
      const passaFiltro =
        this.filtro() === 'todos' ||
        (this.filtro() === 'presencial' && e.formato !== 'ONLINE') ||
        (this.filtro() === 'online' && e.formato !== 'PRESENCIAL') ||
        (this.filtro() === 'gratuitos' && e.gratuito);
      const passaBusca =
        !termo || [e.titulo, e.resumo, e.categoria, e.cidade ?? ''].some((t) => t.toLowerCase().includes(termo));
      return passaFiltro && passaBusca;
    });
  });

  protected readonly fmt = { dia, horario, onde, precoOuGratis, rotuloFormato };

  constructor() {
    this.carregar();
  }

  protected carregar(): void {
    this.erro.set(null);
    this.eventos.set(null);
    this.api.eventos().subscribe({
      next: (lista) => this.eventos.set(lista),
      error: (e: ErroApi) => this.erro.set(e),
    });
  }

  protected limpar(): void {
    this.filtro.set('todos');
    this.busca.set('');
  }
}

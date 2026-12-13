import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { EventoResumo } from '../../core/modelos';
import { Vitrine } from './vitrine';

const evento = (parcial: Partial<EventoResumo>): EventoResumo => ({
  slug: 's',
  titulo: 'Evento',
  resumo: 'Resumo',
  categoria: 'Meetup',
  formato: 'PRESENCIAL',
  cidade: 'Fortaleza',
  uf: 'CE',
  inicio: '2027-01-10T22:00:00Z',
  fim: '2027-01-11T01:00:00Z',
  produtor: 'P',
  precoAPartirDeCentavos: 0,
  gratuito: true,
  esgotado: false,
  ...parcial,
});

describe('Vitrine', () => {
  async function montar(lista: EventoResumo[]) {
    TestBed.configureTestingModule({
      imports: [Vitrine],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    const fixture = TestBed.createComponent(Vitrine);
    const http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('/api/eventos').flush(lista);
    await fixture.whenStable();
    return fixture;
  }

  it('lista os eventos com preço e selo de gratuito', async () => {
    const fixture = await montar([
      evento({ slug: 'a', titulo: 'Meetup Java', gratuito: true }),
      evento({ slug: 'b', titulo: 'Conferência', gratuito: false, precoAPartirDeCentavos: 49000 }),
    ]);
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('Meetup Java');
    expect(texto).toContain('Gratuito');
    expect(texto.replace(/\s/g, ' ')).toContain('R$ 490,00');
  });

  it('filtra só gratuitos', async () => {
    const fixture = await montar([
      evento({ slug: 'a', titulo: 'Meetup Java', gratuito: true }),
      evento({ slug: 'b', titulo: 'Conferência Paga', gratuito: false, precoAPartirDeCentavos: 49000 }),
    ]);
    const botoes = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button'));
    botoes.find((b) => b.textContent?.includes('Gratuitos'))!.click();
    await fixture.whenStable();
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('Meetup Java');
    expect(texto).not.toContain('Conferência Paga');
  });

  it('mostra estado vazio quando não há eventos', async () => {
    const fixture = await montar([]);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Nenhum evento');
  });
});

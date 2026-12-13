import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Api, paraErroApi } from './api';
import { ErroApi } from './modelos';

describe('Api', () => {
  let api: Api;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(Api);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('manda Idempotency-Key ao criar pedido', () => {
    api.criarPedido({ tipoIngressoId: 1, quantidade: 2, compradorNome: 'Ana', compradorEmail: 'a@b.com' }, 'chave-1').subscribe();
    const req = http.expectOne('/api/pedidos');
    expect(req.request.method).toBe('POST');
    expect(req.request.headers.get('Idempotency-Key')).toBe('chave-1');
    req.flush({ id: 'x', codigo: 'K7Q2-M9XA', token: 't', situacao: 'AGUARDANDO_PAGAMENTO' });
  });

  it('manda o token do pedido no cabeçalho, não na URL', () => {
    api.pedido('abc', 'segredo').subscribe();
    const req = http.expectOne('/api/pedidos/abc');
    expect(req.request.headers.get('X-Token-Pedido')).toBe('segredo');
    req.flush({});
  });

  it('converte ProblemDetail em ErroApi com os campos', () => {
    let erro: ErroApi | undefined;
    api.criarPedido({ tipoIngressoId: 1, quantidade: 1, compradorNome: '', compradorEmail: 'x' }, 'k').subscribe({
      error: (e: ErroApi) => (erro = e),
    });
    http.expectOne('/api/pedidos').flush(
      { codigo: 'VALIDACAO', detail: 'Confira os campos destacados.', campos: { compradorNome: 'Informe seu nome.' } },
      { status: 400, statusText: 'Bad Request' },
    );
    expect(erro?.codigo).toBe('VALIDACAO');
    expect(erro?.campos?.['compradorNome']).toBe('Informe seu nome.');
  });

  it('trata servidor fora do ar com mensagem amigável', () => {
    const e = paraErroApi(new HttpErrorResponse({ status: 0 }));
    expect(e.codigo).toBe('SEM_CONEXAO');
    expect(e.mensagem).toContain('servidor');
  });
});

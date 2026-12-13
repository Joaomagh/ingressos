import { contagem, dinheiro, onde, precoOuGratis } from './formatos';

describe('formatos', () => {
  it('formata centavos em reais no padrão brasileiro', () => {
    expect(dinheiro(129000).replace(/\s/g, ' ')).toBe('R$ 1.290,00');
    expect(dinheiro(9900).replace(/\s/g, ' ')).toBe('R$ 99,00');
  });

  it('mostra Gratuito para zero e Esgotado sem preço', () => {
    expect(precoOuGratis(0)).toBe('Gratuito');
    expect(precoOuGratis(null)).toBe('Esgotado');
  });

  it('descreve onde o evento acontece', () => {
    expect(onde({ formato: 'ONLINE', cidade: null, uf: null })).toBe('Online');
    expect(onde({ formato: 'PRESENCIAL', cidade: 'Fortaleza', uf: 'CE' })).toBe('Fortaleza, CE');
    expect(onde({ formato: 'HIBRIDO', cidade: 'São Paulo', uf: 'SP' })).toBe('São Paulo, SP + online');
  });

  it('faz a contagem regressiva em mm:ss sem números negativos', () => {
    expect(contagem(599.4)).toBe('09:59');
    expect(contagem(-3)).toBe('00:00');
  });
});

import { paraCentavos } from './novo-evento';

describe('paraCentavos', () => {
  it('entende o jeito brasileiro de escrever preço', () => {
    expect(paraCentavos('49,90')).toBe(4990);
    expect(paraCentavos('1.200')).toBe(120000);
    expect(paraCentavos('R$ 1.234,56')).toBe(123456);
    expect(paraCentavos('15')).toBe(1500);
  });

  it('vazio é gratuito e texto inválido é recusado', () => {
    expect(paraCentavos('')).toBe(0);
    expect(paraCentavos('abc')).toBeNull();
    expect(paraCentavos('-10')).toBeNull();
  });
});

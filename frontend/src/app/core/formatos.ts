import { Formato } from './modelos';

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const dataLonga = new Intl.DateTimeFormat('pt-BR', {
  weekday: 'short',
  day: '2-digit',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
  timeZone: 'America/Fortaleza',
});
const dataCurta = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: 'short', timeZone: 'America/Fortaleza' });
const hora = new Intl.DateTimeFormat('pt-BR', { hour: '2-digit', minute: '2-digit', timeZone: 'America/Fortaleza' });

/** 129000 → "R$ 1.290,00" */
export function dinheiro(centavos: number): string {
  return moeda.format(centavos / 100);
}

export function precoOuGratis(centavos: number | null | undefined): string {
  if (centavos === null || centavos === undefined) return 'Esgotado';
  return centavos === 0 ? 'Gratuito' : dinheiro(centavos);
}

export function quando(iso: string): string {
  return dataLonga.format(new Date(iso)).replace('.', '');
}

export function dia(iso: string): string {
  return dataCurta.format(new Date(iso)).replace('.', '');
}

const partes = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: 'short', weekday: 'short', timeZone: 'America/Fortaleza' });

/** Pedaços da data para o canhoto do ingresso: { dia: "18", mes: "dez", semana: "sex" }. */
export function canhoto(iso: string): { dia: string; mes: string; semana: string } {
  const p = Object.fromEntries(partes.formatToParts(new Date(iso)).map((x) => [x.type, x.value.replace('.', '')]));
  return { dia: p['day'], mes: p['month'], semana: p['weekday'] };
}

export function horario(iso: string): string {
  return hora.format(new Date(iso));
}

export function rotuloFormato(formato: Formato): string {
  return { PRESENCIAL: 'Presencial', ONLINE: 'Online', HIBRIDO: 'Híbrido' }[formato];
}

export function onde(evento: { formato: Formato; cidade: string | null; uf?: string | null }): string {
  if (evento.formato === 'ONLINE') return 'Online';
  const lugar = [evento.cidade, evento.uf].filter(Boolean).join(', ');
  return evento.formato === 'HIBRIDO' ? `${lugar} + online` : lugar;
}

/** Segundos restantes em "mm:ss". */
export function contagem(segundos: number): string {
  const s = Math.max(0, Math.floor(segundos));
  return `${String(Math.floor(s / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`;
}

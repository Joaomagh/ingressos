import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

/** Paletas da capa. A escolha é determinística pelo slug: o mesmo evento tem sempre a mesma capa. */
const PALETAS = [
  ['#5b3df5', '#0fb5a6'],
  ['#e0457b', '#f39c3d'],
  ['#1e6bff', '#7b5cff'],
  ['#0f9d76', '#1fb6d6'],
  ['#ff6a3d', '#c2286f'],
  ['#3a3f58', '#5b3df5'],
];

function hash(texto: string): number {
  let h = 0;
  for (const c of texto) h = (h * 31 + c.charCodeAt(0)) >>> 0;
  return h;
}

/**
 * Capa gerada em SVG/CSS. Não depende de imagem externa: a vitrine nunca quebra
 * por causa de um link de foto fora do ar.
 */
@Component({
  selector: 'app-capa-evento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block overflow-hidden', role: 'img', '[attr.aria-label]': '"Capa: " + titulo()' },
  template: `
    <div class="relative h-full w-full" [style.background]="fundo()">
      <svg class="absolute inset-0 h-full w-full opacity-25 mix-blend-overlay" preserveAspectRatio="none">
        <defs>
          <pattern [attr.id]="'p' + semente()" width="28" height="28" patternUnits="userSpaceOnUse"
            [attr.patternTransform]="'rotate(' + (semente() % 60) + ')'">
            <circle cx="2" cy="2" r="1.6" fill="white" />
          </pattern>
        </defs>
        <rect width="100%" height="100%" [attr.fill]="'url(#p' + semente() + ')'" />
      </svg>
      <div class="absolute -right-10 -bottom-16 h-56 w-56 rounded-full bg-white/15 blur-2xl"></div>
      <div class="absolute inset-0 flex flex-col justify-between p-4 text-white">
        <span class="w-fit rounded-full bg-black/25 px-2.5 py-1 text-xs font-semibold tracking-wide uppercase backdrop-blur">
          {{ categoria() }}
        </span>
        <span class="font-mono text-4xl leading-none font-bold tracking-tight opacity-90 sm:text-5xl">{{ sigla() }}</span>
      </div>
    </div>
  `,
})
export class CapaEvento {
  readonly slug = input.required<string>();
  readonly titulo = input.required<string>();
  readonly categoria = input('');

  protected readonly semente = computed(() => hash(this.slug()));
  protected readonly fundo = computed(() => {
    const [a, b] = PALETAS[this.semente() % PALETAS.length];
    return `linear-gradient(135deg, ${a}, ${b})`;
  });
  protected readonly sigla = computed(() => {
    const palavras = this.titulo()
      .replace(/[^\p{L}\p{N}\s]/gu, ' ')
      .split(/\s+/)
      .filter((p) => p.length > 2);
    return palavras.slice(0, 2).map((p) => p[0].toUpperCase()).join('') || '{ }';
  });
}

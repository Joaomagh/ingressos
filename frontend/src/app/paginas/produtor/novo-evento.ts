import { KeyValuePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { AbstractControl, FormArray, FormGroup, NonNullableFormBuilder, ReactiveFormsModule, ValidatorFn, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api } from '../../core/api';
import { dinheiro } from '../../core/formatos';
import { ErroApi, Formato, NovoEvento } from '../../core/modelos';
import { Toasts } from '../../core/toasts';
import { Icone } from '../../shared/icone';

const CATEGORIAS = ['Conferência', 'Workshop', 'Meetup', 'Live', 'Curso', 'Imersão', 'Hackathon'];
const UFS = 'AC AL AM AP BA CE DF ES GO MA MG MS MT PA PB PE PI PR RJ RN RO RR RS SC SE SP TO'.split(' ');

/** "2027-03-10T19:00" (horário local do navegador) → ISO em UTC. */
const paraIso = (local: string) => new Date(local).toISOString();
/** Preço digitado em reais ("49,90", "1.200") → centavos. */
export function paraCentavos(texto: string): number | null {
  const limpo = texto.trim().replace(/\s|R\$/g, '').replace(/\./g, '').replace(',', '.');
  if (limpo === '') return 0;
  const valor = Number(limpo);
  return Number.isFinite(valor) && valor >= 0 ? Math.round(valor * 100) : null;
}

const preco: ValidatorFn = (c: AbstractControl) => (paraCentavos(String(c.value ?? '')) === null ? { preco: true } : null);

@Component({
  selector: 'app-novo-evento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, RouterLink, Icone, KeyValuePipe],
  templateUrl: './novo-evento.html',
})
export class NovoEventoPagina {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly toasts = inject(Toasts);

  protected readonly categorias = CATEGORIAS;
  protected readonly ufs = UFS;
  protected readonly formatos: { valor: Formato; rotulo: string }[] = [
    { valor: 'PRESENCIAL', rotulo: 'Presencial' },
    { valor: 'ONLINE', rotulo: 'Online' },
    { valor: 'HIBRIDO', rotulo: 'Híbrido' },
  ];

  protected readonly form = this.fb.group({
    titulo: ['', [Validators.required, Validators.minLength(5), Validators.maxLength(160)]],
    resumo: ['', [Validators.required, Validators.maxLength(300)]],
    descricao: ['', [Validators.required, Validators.maxLength(5000)]],
    categoria: ['Meetup', Validators.required],
    formato: this.fb.control<Formato>('PRESENCIAL'),
    localNome: ['', Validators.maxLength(160)],
    cidade: ['', Validators.maxLength(80)],
    uf: ['CE'],
    inicio: ['', Validators.required],
    fim: ['', Validators.required],
    atividades: this.fb.array<FormGroup>([]),
    tipos: this.fb.array([this.novoTipo('Inscrição')]),
  });

  private readonly valor = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });
  protected readonly online = computed(() => this.valor().formato === 'ONLINE');
  protected readonly capacidade = computed(() =>
    (this.valor().tipos ?? []).reduce((s, t) => s + (t.lotes ?? []).reduce((a, l) => a + (Number(l.quantidade) || 0), 0), 0),
  );
  protected readonly gratuito = computed(() =>
    (this.valor().tipos ?? []).every((t) => (t.lotes ?? []).every((l) => paraCentavos(l.preco ?? '') === 0)),
  );

  protected readonly tentou = signal(false);
  protected readonly enviando = signal(false);
  protected readonly erroServidor = signal<ErroApi | null>(null);
  protected readonly fmt = { dinheiro, paraCentavos };

  get tipos() {
    return this.form.controls.tipos;
  }
  get atividades() {
    return this.form.controls.atividades;
  }
  lotes(i: number) {
    return this.tipos.at(i).controls.lotes;
  }

  private novoTipo(nome = '') {
    return this.fb.group({
      nome: [nome, [Validators.required, Validators.maxLength(80)]],
      descricao: ['', Validators.maxLength(300)],
      limitePorPedido: [4, [Validators.required, Validators.min(1), Validators.max(10)]],
      lotes: this.fb.array([this.novoLote('1º lote')]),
    });
  }

  private novoLote(nome = '') {
    return this.fb.group({
      nome: [nome, [Validators.required, Validators.maxLength(60)]],
      preco: this.fb.control('0', { validators: [preco] }),
      quantidade: [50, [Validators.required, Validators.min(1), Validators.max(100_000)]],
    });
  }

  protected adicionarTipo(): void {
    if (this.tipos.length < 5) this.tipos.push(this.novoTipo());
  }
  protected adicionarLote(i: number): void {
    const lotes = this.lotes(i);
    if (lotes.length < 5) lotes.push(this.novoLote(`${lotes.length + 1}º lote`));
  }
  protected adicionarAtividade(): void {
    if (this.atividades.length >= 20) return;
    this.atividades.push(
      this.fb.group({
        inicio: [this.form.controls.inicio.value, Validators.required],
        titulo: ['', [Validators.required, Validators.maxLength(160)]],
        palestrante: ['', Validators.maxLength(120)],
      }),
    );
  }
  protected remover(lista: FormArray, i: number): void {
    lista.removeAt(i);
  }

  protected invalido(c: { invalid: boolean; touched: boolean }): boolean {
    return c.invalid && (c.touched || this.tentou());
  }

  /** Regras que dependem de mais de um campo. */
  protected readonly problemas = computed(() => {
    const v = this.valor();
    const lista: string[] = [];
    if (v.inicio && v.fim && new Date(v.fim) <= new Date(v.inicio)) lista.push('O fim precisa ser depois do início.');
    if (v.inicio && new Date(v.inicio).getTime() < Date.now() + 3_600_000) lista.push('O evento precisa começar daqui a pelo menos 1 hora.');
    if (v.formato !== 'ONLINE' && !v.cidade?.trim()) lista.push('Informe a cidade do evento presencial ou híbrido.');
    return lista;
  });

  protected publicar(evento: SubmitEvent): void {
    evento.preventDefault();
    this.tentou.set(true);
    this.erroServidor.set(null);
    this.form.markAllAsTouched();
    if (this.form.invalid || this.problemas().length) {
      queueMicrotask(() => document.querySelector<HTMLElement>('[aria-invalid="true"], #problemas')?.focus());
      return;
    }
    const v = this.form.getRawValue();
    const online = v.formato === 'ONLINE';
    const corpo: NovoEvento = {
      titulo: v.titulo,
      resumo: v.resumo,
      descricao: v.descricao,
      categoria: v.categoria,
      formato: v.formato,
      localNome: online ? null : v.localNome || null,
      cidade: online ? null : v.cidade,
      uf: online ? null : v.uf,
      inicio: paraIso(v.inicio),
      fim: paraIso(v.fim),
      atividades: v.atividades.map((a) => ({ inicio: paraIso(a['inicio']), titulo: a['titulo'], palestrante: a['palestrante'] || null })),
      tipos: v.tipos.map((t) => ({
        nome: t.nome,
        descricao: t.descricao || null,
        limitePorPedido: Number(t.limitePorPedido),
        lotes: t.lotes.map((l) => ({ nome: l.nome, precoCentavos: paraCentavos(l.preco)!, quantidade: Number(l.quantidade) })),
      })),
    };
    this.enviando.set(true);
    this.api.criarEvento(corpo).subscribe({
      next: (criado) => {
        this.toasts.sucesso('Evento publicado! Ele já aparece na vitrine.');
        this.router.navigate(['/eventos', criado.slug]);
      },
      error: (e: ErroApi) => {
        this.enviando.set(false);
        this.erroServidor.set(e);
        queueMicrotask(() => document.getElementById('problemas')?.focus());
      },
    });
  }
}

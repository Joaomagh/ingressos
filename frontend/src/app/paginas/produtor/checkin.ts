import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  inject,
  input,
  numberAttribute,
  signal,
  viewChild,
} from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Api } from '../../core/api';
import { horario } from '../../core/formatos';
import { ErroApi, ResultadoCheckin } from '../../core/modelos';
import { Icone } from '../../shared/icone';

/** BarcodeDetector existe no Chrome/Edge para Android e desktop; no resto, o código é digitado. */
interface DetectorDeCodigo {
  detect(fonte: CanvasImageSource): Promise<{ rawValue: string }[]>;
}
declare const BarcodeDetector: { new (opcoes: { formats: string[] }): DetectorDeCodigo } | undefined;

interface Leitura extends ResultadoCheckin {
  codigo: string;
  em: Date;
}

@Component({
  selector: 'app-checkin',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, Icone],
  template: `
    <div class="container-app max-w-xl py-6">
      <a [routerLink]="['/produtor/eventos', id()]" class="btn-fantasma -ml-3 mb-2"><app-icone nome="voltar" [tamanho]="16" /> Evento</a>
      <h1 class="text-2xl font-bold tracking-tight text-ink">Check-in</h1>
      <p class="text-muted">{{ evento.value()?.evento?.titulo }}</p>

      @if (ultima(); as u) {
        <div class="mt-5 animate-entrar rounded-(--radius-card) p-5 text-center" role="status" aria-live="assertive"
          [class]="u.resultado === 'LIBERADO' ? 'bg-emerald-700 text-white' : 'bg-red-700 text-white'">
          <div class="mx-auto mb-2 grid h-14 w-14 place-items-center rounded-full bg-white/20">
            <app-icone [nome]="u.resultado === 'LIBERADO' ? 'check' : 'x'" [tamanho]="30" />
          </div>
          <p class="text-2xl font-bold">{{ u.resultado === 'LIBERADO' ? 'Entrada liberada' : 'Entrada negada' }}</p>
          @if (u.titular) { <p class="mt-1 text-lg">{{ u.titular }} · {{ u.tipo }}</p> }
          @if (u.resultado !== 'LIBERADO') {
            <p class="mt-1 text-sm opacity-90">
              {{ u.mensagem }}
              @if (u.resultado === 'JA_UTILIZADO' && u.checkinEm) { (às {{ fmt.horario(u.checkinEm) }}) }
            </p>
          }
        </div>
      }

      <section class="card mt-5 overflow-hidden">
        @if (temDetector) {
          <div class="relative aspect-square bg-black sm:aspect-video">
            <video #video class="h-full w-full object-cover" playsinline muted [class.hidden]="!cameraAtiva()"></video>
            @if (cameraAtiva()) {
              <div class="pointer-events-none absolute inset-[18%] rounded-2xl border-4 border-white/80"></div>
            } @else {
              <div class="absolute inset-0 grid place-items-center p-6 text-center text-white">
                <div>
                  <app-icone nome="camera" [tamanho]="40" />
                  <p class="mt-2 text-sm opacity-80">{{ erroCamera() ?? 'Aponte a câmera para o QR do ingresso.' }}</p>
                  <button class="btn-primario mt-4" (click)="ligarCamera()">Ligar câmera</button>
                </div>
              </div>
            }
          </div>
        } @else {
          <p class="bg-surface-2 p-4 text-sm text-muted">
            Este navegador não lê QR pela câmera. Digite o código impresso abaixo do QR.
          </p>
        }
        <form class="flex gap-2 p-4" (submit)="enviarManual($event)">
          <label class="sr-only" for="codigo">Código do ingresso</label>
          <input id="codigo" class="campo font-mono uppercase" placeholder="ING-…" autocomplete="off" autocapitalize="characters"
            [value]="manual()" (input)="manual.set($any($event.target).value)" />
          <button class="btn-primario" [disabled]="!manual().trim() || processando()">Validar</button>
        </form>
      </section>

      @if (historico().length) {
        <section class="mt-6">
          <h2 class="text-sm font-semibold tracking-wide text-muted uppercase">Últimas leituras</h2>
          <ul class="card mt-2 divide-y divide-line">
            @for (l of historico(); track l.em.getTime()) {
              <li class="flex items-center gap-3 px-4 py-2.5 text-sm">
                <span [class]="l.resultado === 'LIBERADO' ? 'text-ok' : 'text-danger'">
                  <app-icone [nome]="l.resultado === 'LIBERADO' ? 'check' : 'x'" [tamanho]="16" />
                </span>
                <span class="flex-1 truncate text-ink">{{ l.titular ?? l.codigo }}</span>
                <span class="text-xs text-muted tabular-nums">{{ l.em.toLocaleTimeString('pt-BR') }}</span>
              </li>
            }
          </ul>
        </section>
      }
    </div>
  `,
})
export class Checkin {
  private readonly api = inject(Api);
  private readonly destroy = inject(DestroyRef);
  readonly id = input.required({ transform: numberAttribute });

  private readonly video = viewChild<ElementRef<HTMLVideoElement>>('video');
  protected readonly evento = rxResource({ params: () => this.id(), stream: ({ params }) => this.api.eventoPainel(params) });

  protected readonly temDetector = typeof BarcodeDetector !== 'undefined';
  protected readonly cameraAtiva = signal(false);
  protected readonly erroCamera = signal<string | null>(null);
  protected readonly manual = signal('');
  protected readonly processando = signal(false);
  protected readonly historico = signal<Leitura[]>([]);
  protected readonly ultima = computed(() => this.historico()[0] ?? null);
  protected readonly fmt = { horario };

  private stream: MediaStream | null = null;
  private ultimoCodigo = '';
  private ultimoEm = 0;
  private laco: number | null = null;

  constructor() {
    this.destroy.onDestroy(() => this.desligarCamera());
  }

  protected async ligarCamera(): Promise<void> {
    this.erroCamera.set(null);
    try {
      this.stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' }, audio: false });
      this.cameraAtiva.set(true);
      queueMicrotask(async () => {
        const video = this.video()?.nativeElement;
        if (!video || !this.stream) return;
        video.srcObject = this.stream;
        await video.play();
        this.ler(video);
      });
    } catch {
      this.erroCamera.set('Não foi possível usar a câmera. Verifique a permissão ou digite o código.');
    }
  }

  private ler(video: HTMLVideoElement): void {
    const detector = new BarcodeDetector!({ formats: ['qr_code'] });
    const passo = async () => {
      if (!this.cameraAtiva()) return;
      try {
        const codigos = await detector.detect(video);
        const valor = codigos[0]?.rawValue;
        // ignora o mesmo QR por 3 s para não validar duas vezes seguidas
        if (valor && !(valor === this.ultimoCodigo && Date.now() - this.ultimoEm < 3000)) {
          this.ultimoCodigo = valor;
          this.ultimoEm = Date.now();
          this.validar(valor);
        }
      } catch {
        /* quadro sem leitura: segue */
      }
      this.laco = requestAnimationFrame(passo);
    };
    this.laco = requestAnimationFrame(passo);
  }

  private desligarCamera(): void {
    if (this.laco) cancelAnimationFrame(this.laco);
    this.stream?.getTracks().forEach((t) => t.stop());
    this.stream = null;
    this.cameraAtiva.set(false);
  }

  protected enviarManual(evento: SubmitEvent): void {
    evento.preventDefault();
    const codigo = this.manual().trim();
    if (!codigo) return;
    this.validar(codigo);
    this.manual.set('');
  }

  private validar(codigo: string): void {
    this.processando.set(true);
    this.api.checkin(this.id(), codigo).subscribe({
      next: (r) => {
        this.processando.set(false);
        this.historico.update((h) => [{ ...r, codigo, em: new Date() }, ...h].slice(0, 15));
        navigator.vibrate?.(r.resultado === 'LIBERADO' ? 80 : [60, 60, 60]);
      },
      error: (e: ErroApi) => {
        this.processando.set(false);
        this.historico.update((h) => [
          { resultado: 'NAO_ENCONTRADO', titular: null, tipo: null, checkinEm: null, mensagem: e.mensagem, codigo, em: new Date() },
          ...h,
        ]);
      },
    });
  }
}

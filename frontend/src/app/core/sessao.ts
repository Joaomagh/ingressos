import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { SessaoProdutor } from './modelos';
import { Toasts } from './toasts';

const CHAVE = 'ingressos.sessao-produtor';

/** Sessão do produtor demo. Fica no sessionStorage: some ao fechar a aba. */
@Injectable({ providedIn: 'root' })
export class Sessao {
  private readonly atual = signal<SessaoProdutor | null>(this.ler());

  readonly produtor = computed(() => this.atual()?.produtor ?? null);
  readonly ativa = computed(() => {
    const s = this.atual();
    return !!s && new Date(s.expiraEm).getTime() > Date.now();
  });

  token(): string | null {
    return this.ativa() ? this.atual()!.token : null;
  }

  entrar(sessao: SessaoProdutor): void {
    sessionStorage.setItem(CHAVE, JSON.stringify(sessao));
    this.atual.set(sessao);
  }

  sair(): void {
    sessionStorage.removeItem(CHAVE);
    this.atual.set(null);
  }

  private ler(): SessaoProdutor | null {
    try {
      const bruto = sessionStorage.getItem(CHAVE);
      return bruto ? (JSON.parse(bruto) as SessaoProdutor) : null;
    } catch {
      return null;
    }
  }
}

/**
 * Anexa o Bearer nas rotas do painel. Só 401 derruba a sessão: um 403 ou 404 é erro
 * da ação e aparece como mensagem, nunca como "sessão caiu" (lição do CredPay).
 */
export const autenticacaoInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith('/api/produtor')) return next(req);
  const sessao = inject(Sessao);
  const router = inject(Router);
  const toasts = inject(Toasts);
  const token = sessao.token();
  return next(token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req).pipe(
    catchError((e: unknown) => {
      if (e instanceof HttpErrorResponse && e.status === 401) {
        sessao.sair();
        toasts.erro('Sua sessão expirou. Entre de novo.');
        router.navigate(['/produtor/entrar']);
      }
      return throwError(() => e);
    }),
  );
};

export const exigeProdutor: CanActivateFn = () => {
  const sessao = inject(Sessao);
  return sessao.ativa() ? true : inject(Router).createUrlTree(['/produtor/entrar']);
};

import { Injectable, signal } from '@angular/core';

export type TipoToast = 'sucesso' | 'erro' | 'info';

export interface Toast {
  id: number;
  tipo: TipoToast;
  texto: string;
}

@Injectable({ providedIn: 'root' })
export class Toasts {
  private proximo = 1;
  readonly lista = signal<Toast[]>([]);

  mostrar(texto: string, tipo: TipoToast = 'info', duracaoMs = 4000): void {
    const toast = { id: this.proximo++, tipo, texto };
    this.lista.update((l) => [...l, toast].slice(-3));
    setTimeout(() => this.fechar(toast.id), duracaoMs);
  }

  sucesso(texto: string): void {
    this.mostrar(texto, 'sucesso');
  }

  erro(texto: string): void {
    this.mostrar(texto, 'erro', 6000);
  }

  fechar(id: number): void {
    this.lista.update((l) => l.filter((t) => t.id !== id));
  }
}

import { DOCUMENT } from '@angular/common';
import { Injectable, inject, signal } from '@angular/core';

type Tema = 'claro' | 'escuro';
const CHAVE = 'ingressos.tema';

@Injectable({ providedIn: 'root' })
export class TemaService {
  private readonly doc = inject(DOCUMENT);
  readonly tema = signal<Tema>(this.inicial());

  constructor() {
    this.aplicar(this.tema());
  }

  alternar(): void {
    const novo: Tema = this.tema() === 'escuro' ? 'claro' : 'escuro';
    this.tema.set(novo);
    localStorage.setItem(CHAVE, novo);
    this.aplicar(novo);
  }

  private inicial(): Tema {
    const salvo = localStorage.getItem(CHAVE) as Tema | null;
    if (salvo) return salvo;
    return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'escuro' : 'claro';
  }

  private aplicar(tema: Tema): void {
    this.doc.documentElement.classList.toggle('dark', tema === 'escuro');
  }
}

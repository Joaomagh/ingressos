import { Routes } from '@angular/router';
import { exigeProdutor } from './core/sessao';

export const routes: Routes = [
  { path: '', title: 'Eventos de tecnologia · ingressos.dev', loadComponent: () => import('./paginas/vitrine/vitrine').then((m) => m.Vitrine) },
  { path: 'eventos/:slug', loadComponent: () => import('./paginas/evento/evento').then((m) => m.EventoPagina) },
  { path: 'eventos/:slug/checkout', title: 'Checkout · ingressos.dev', loadComponent: () => import('./paginas/checkout/checkout').then((m) => m.Checkout) },
  { path: 'pedidos/:id', title: 'Seu pedido · ingressos.dev', loadComponent: () => import('./paginas/pedido/pedido').then((m) => m.PedidoPagina) },
  { path: 'produtor/entrar', title: 'Área do produtor · ingressos.dev', loadComponent: () => import('./paginas/produtor/entrar').then((m) => m.EntrarProdutor) },
  {
    path: 'produtor',
    canActivate: [exigeProdutor],
    children: [
      { path: '', title: 'Painel · ingressos.dev', loadComponent: () => import('./paginas/produtor/painel').then((m) => m.Painel) },
      { path: 'eventos/novo', title: 'Novo evento · Painel', loadComponent: () => import('./paginas/produtor/novo-evento').then((m) => m.NovoEventoPagina) },
      { path: 'eventos/:id', title: 'Evento · Painel', loadComponent: () => import('./paginas/produtor/evento-painel').then((m) => m.EventoPainelPagina) },
      { path: 'eventos/:id/checkin', title: 'Check-in · Painel', loadComponent: () => import('./paginas/produtor/checkin').then((m) => m.Checkin) },
    ],
  },
  { path: '**', title: 'Página não encontrada', loadComponent: () => import('./paginas/nao-encontrada').then((m) => m.NaoEncontrada) },
];

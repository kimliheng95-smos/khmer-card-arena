import { Routes } from '@angular/router';

import { authGuard } from './core/guards/auth-guard';

export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./features/home/home-hero/home-hero').then((m) => m.HomeHero),
  },
  {
    path: 'login',
    loadComponent: () =>
      import('./features/auth/login/login').then((m) => m.Login),
  },
  {
    path: 'register',
    loadComponent: () =>
      import('./features/auth/register/register').then((m) => m.Register),
  },
  {
    path: 'contact',
    loadComponent: () =>
      import('./features/contact/contact').then((m) => m.Contact),
  },
  {
    path: 'lobby',
    loadComponent: () =>
      import('./features/lobby/lobby/lobby').then((m) => m.Lobby),
    canActivate: [authGuard],
  },
  {
    path: 'room/:roomId',
    loadComponent: () =>
      import('./features/room/room-lobby/room-lobby').then((m) => m.RoomLobby),
    canActivate: [authGuard],
  },
  {
    path: 'game/:roomId',
    loadComponent: () =>
      import('./features/game/game-container/game-container').then((m) => m.GameContainer),
    canActivate: [authGuard],
  },
  {
    path: '**',
    redirectTo: '',
  },
];

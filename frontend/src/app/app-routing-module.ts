import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { AuthLoginComponent } from './components/auth/auth-login/auth-login.component';
import { AuthRegisterComponent } from './components/auth/auth-register/auth-register.component';
import { IndexComponent } from './components/home/index/index.component';
import { LobbyComponent } from './components/game/lobby/lobby.component';
import { RoomComponent } from './components/game/room/room.component';
import { authGuard } from './guards/auth-guard';

const routes: Routes = [
  {
    path: 'auth',
    children: [
      { path: 'login', component: AuthLoginComponent },
      { path: 'register', component: AuthRegisterComponent },
      { path: '', redirectTo: 'login', pathMatch: 'full' }
    ]
  },
  {
    path: 'home',
    children: [
      { path: 'index', component: IndexComponent },
      { path: '', redirectTo: 'index', pathMatch: 'full' },
    ],
    canActivate: [authGuard]
  },
  {
    path: 'game',
    children: [
      { path: 'lobby', component: LobbyComponent },
      { path: 'room/:gameId', component: RoomComponent },
      { path: '', redirectTo: 'lobby', pathMatch: 'full' }
    ],
    canActivate: [authGuard]
  },
  { path: '', redirectTo: 'home', pathMatch: 'full' }
];

@NgModule({
  imports: [RouterModule.forRoot(routes)],
  exports: [RouterModule]
})
export class AppRoutingModule {
}

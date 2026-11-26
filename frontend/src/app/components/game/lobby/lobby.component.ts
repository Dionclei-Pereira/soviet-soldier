import { Component, OnInit, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { finalize } from 'rxjs';
import { IGameResponse } from '../../../interfaces/game.interface';
import { GameService } from '../../../services/game.service';

@Component({
  selector: 'app-lobby',
  standalone: false,
  templateUrl: './lobby.component.html',
  styleUrl: './lobby.component.scss',
})
export class LobbyComponent implements OnInit {
  games = signal<IGameResponse[]>([]);
  loading = signal<boolean>(false);
  error = signal<string>('');

  private readonly gameService = inject(GameService);
  private readonly router = inject(Router);

  ngOnInit(): void {
    this.loadGames();
  }

  loadGames(): void {
    this.loading.set(true);
    this.gameService.listGames()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (games) => this.games.set(games),
        error: () => this.error.set('LOBBY_LOAD_ERROR')
      });
  }

  createGame(): void {
    this.error.set('');
    this.loading.set(true);
    this.gameService.createGame()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (game) => this.router.navigate(['/game/room', game.gameId]),
        error: () => this.error.set('LOBBY_CREATE_ERROR')
      });
  }

  joinGame(gameId: string): void {
    this.error.set('');
    this.loading.set(true);
    this.gameService.joinGame(gameId)
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: () => this.router.navigate(['/game/room', gameId]),
        error: () => this.error.set('LOBBY_JOIN_ERROR')
      });
  }
}

import { Component, DestroyRef, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { Observable, interval, startWith } from 'rxjs';
import { IGameResponse, IPlayerResponse } from '../../../interfaces/game.interface';
import { AuthService } from '../../../services/auth.service';
import { GameService } from '../../../services/game.service';

interface DisplayCard {
  code: string;
  rank: string;
  suit: string;
  red: boolean;
}

@Component({
  selector: 'app-room',
  standalone: false,
  templateUrl: './room.component.html',
  styleUrl: './room.component.scss',
})
export class RoomComponent implements OnInit, OnDestroy {
  gameId = '';
  game = signal<IGameResponse | null>(null);
  cards = signal<string[]>([]);
  error = signal<string>('');

  username = inject(AuthService).getUsername();

  me = computed<IPlayerResponse | null>(() => {
    const game = this.game();
    if (!game || !this.username) return null;
    return game.players.find((player) => player.username === this.username) ?? null;
  });

  myIndex = computed(() => {
    const game = this.game();
    const me = this.me();
    return game && me ? game.players.indexOf(me) : -1;
  });

  isMyTurn = computed(() => {
    const game = this.game();
    return !!game && game.status === 'PLAYER_TURN' && game.currentPlayerIndex === this.myIndex();
  });

  isTrucoPendingForMe = computed(() => {
    const game = this.game();
    return !!game && game.status === 'TRUCO' && !!this.username && game.trucoPending.includes(this.username);
  });

  canCallTruco = computed(() => {
    const game = this.game();
    if (!game || !this.isMyTurn() || game.isTruco) return false;
    const maxPoints = Math.max(0, ...game.players.map((player) => player.points));
    return maxPoints + game.round * 2 <= 12;
  });

  canStart = computed(() => {
    const game = this.game();
    return !!game && game.status === 'WAITING' && game.owner === this.username && game.players.length >= 2;
  });

  winnerPlayer = computed<IPlayerResponse | null>(() => {
    const game = this.game();
    if (!game || game.status !== 'FINISHED' || game.winnerIndex < 0) return null;
    return game.players[game.winnerIndex] ?? null;
  });

  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly gameService = inject(GameService);
  private readonly authService = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.gameId = this.route.snapshot.paramMap.get('gameId') ?? '';
    interval(1000)
      .pipe(startWith(0), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.refresh());
  }

  ngOnDestroy(): void {
    if (this.gameId) {
      this.gameService.leaveGame(this.gameId).subscribe({ error: () => {} });
    }
  }

  refresh(): void {
    if (!this.gameId) return;
    this.gameService.getGame(this.gameId).subscribe({
      next: (game) => {
        this.game.set(game);
        this.loadCards(game);
      },
      error: () => {}
    });
  }

  loadCards(game: IGameResponse): void {
    if (game.status === 'WAITING' || game.status === 'FINISHED') {
      this.cards.set([]);
      return;
    }
    this.gameService.getCards(this.gameId).subscribe({
      next: (cards) => this.cards.set(cards),
      error: () => {}
    });
  }

  play(index: number): void {
    this.action(() => this.gameService.playCard(this.gameId, index));
  }

  callTruco(): void {
    this.action(() => this.gameService.callTruco(this.gameId));
  }

  acceptTruco(): void {
    this.action(() => this.gameService.acceptTruco(this.gameId));
  }

  declineTruco(): void {
    this.action(() => this.gameService.declineTruco(this.gameId));
  }

  startGame(): void {
    this.action(() => this.gameService.startGame(this.gameId));
  }

  leave(): void {
    this.gameService.leaveGame(this.gameId).subscribe({
      complete: () => this.router.navigate(['/game/lobby']),
      error: () => this.router.navigate(['/game/lobby'])
    });
  }

  playedCard(username: string): DisplayCard | null {
    const card = this.game()?.playedCards[username];
    return card ? this.parseCard(card) : null;
  }

  cardBacks(count: number): number[] {
    return Array(Math.max(0, count)).fill(0);
  }

  parseCard(code: string): DisplayCard {
    const [letter, rank] = code.split('_');
    const suits: Record<string, { suit: string; red: boolean }> = {
      H: { suit: '♥', red: true },
      D: { suit: '♦', red: true },
      C: { suit: '♣', red: false },
      S: { suit: '♠', red: false }
    };
    const suit = suits[letter] ?? { suit: '?', red: false };
    return { code, rank, suit: suit.suit, red: suit.red };
  }

  private action(fn: () => Observable<unknown>): void {
    this.error.set('');
    fn().subscribe({
      next: () => this.refresh(),
      error: () => this.error.set('ROOM_ACTION_ERROR')
    });
  }
}

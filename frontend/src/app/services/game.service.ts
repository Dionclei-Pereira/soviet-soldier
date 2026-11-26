import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../environment/environment.dev';
import { IGameResponse } from '../interfaces/game.interface';

@Injectable({
  providedIn: 'root'
})
export class GameService {

  constructor(private readonly http: HttpClient) {}

  createGame(): Observable<IGameResponse> {
    return this.http.post<IGameResponse>(environment.apiUrl + 'game', {});
  }

  listGames(): Observable<IGameResponse[]> {
    return this.http.get<IGameResponse[]>(environment.apiUrl + 'game');
  }

  getGame(gameId: string): Observable<IGameResponse> {
    return this.http.get<IGameResponse>(environment.apiUrl + `game/${gameId}`);
  }

  joinGame(gameId: string): Observable<IGameResponse> {
    return this.http.post<IGameResponse>(environment.apiUrl + `game/${gameId}/join`, {});
  }

  leaveGame(gameId: string): Observable<void> {
    return this.http.post<void>(environment.apiUrl + `game/${gameId}/leave`, {});
  }

  startGame(gameId: string): Observable<void> {
    return this.http.post<void>(environment.apiUrl + `game/${gameId}/start`, {});
  }

  playCard(gameId: string, cardIndex: number): Observable<void> {
    return this.http.post<void>(environment.apiUrl + `game/${gameId}/play/${cardIndex}`, {});
  }

  callTruco(gameId: string): Observable<void> {
    return this.http.post<void>(environment.apiUrl + `game/${gameId}/truco`, {});
  }

  acceptTruco(gameId: string): Observable<void> {
    return this.http.post<void>(environment.apiUrl + `game/${gameId}/truco/accept`, {});
  }

  declineTruco(gameId: string): Observable<void> {
    return this.http.post<void>(environment.apiUrl + `game/${gameId}/truco/decline`, {});
  }

  getCards(gameId: string): Observable<string[]> {
    return this.http.get<string[]>(environment.apiUrl + `game/${gameId}/cards`);
  }
}

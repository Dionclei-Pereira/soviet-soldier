export type GameStatus =
  | 'WAITING'
  | 'ROUND_START'
  | 'PLAYER_TURN'
  | 'TRUCO'
  | 'ROUND_END'
  | 'FINISHED';

export type CardSuit = 'SPADES' | 'DIAMONDS' | 'HEARTS' | 'CLUBS';

export interface IPlayerResponse {
  id: string;
  username: string;
  name: string;
  points: number;
  cardsQuantity: number;
}

export interface IGameResponse {
  gameId: string;
  players: IPlayerResponse[];
  owner: string;
  round: number;
  isTruco: boolean;
  currentPlayerIndex: number;
  playedCards: Record<string, string>;
  status: GameStatus;
  time: number;
  trucoCallerIndex: number;
  trucoPending: string[];
  winnerIndex: number;
}

export interface IGameEvent {
  type: string;
  payload: IGameResponse | null;
}

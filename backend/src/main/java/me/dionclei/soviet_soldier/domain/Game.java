package me.dionclei.soviet_soldier.domain;

import me.dionclei.soviet_soldier.domain.enums.Card;
import me.dionclei.soviet_soldier.domain.enums.GameEventType;
import me.dionclei.soviet_soldier.dto.GameResponse;
import me.dionclei.soviet_soldier.enums.GameStatus;
import me.dionclei.soviet_soldier.exceptions.GameException;

import java.util.*;

public class Game {

    private static final int MAX_PLAYERS = 4;
    private static final int WINNING_POINTS = 12;
    private static final int SECONDS_PER_TURN = 15;

    private final String gameId;
    private GameStatus status;
    private List<Player> players = new ArrayList<>();
    private final String owner;
    private Integer round;
    private Integer time;
    private Boolean isTruco;
    private Integer currentPlayerIndex;
    private List<Card> cards = new ArrayList<>();
    private Map<String, Card> playedCards = new LinkedHashMap<>();
    private Integer trucoCallerIndex;
    private Set<String> trucoPending = new HashSet<>();
    private Boolean trucoAccepted;
    private Integer forcedWinnerIndex;
    private Integer winnerIndex;

    public Game(String owner, String gameId) {
        this.gameId = gameId;
        this.owner = owner;
        this.round = 3;
        this.time = SECONDS_PER_TURN;
        this.isTruco = false;
        this.currentPlayerIndex = 0;
        this.status = GameStatus.WAITING;
        this.trucoCallerIndex = -1;
        this.trucoAccepted = false;
        this.winnerIndex = -1;
    }

    public GameResponse toDTO() {
        return new GameResponse(
                this.gameId,
                this.players.stream().map(Player::toDTO).toList(),
                this.owner,
                this.round,
                this.isTruco,
                this.currentPlayerIndex,
                new LinkedHashMap<>(this.playedCards),
                this.status,
                this.time,
                this.trucoCallerIndex,
                new ArrayList<>(this.trucoPending),
                this.winnerIndex
        );
    }

    public List<GameEvent> update() {
        List<GameEvent> events = new ArrayList<>();
        switch (this.status) {
            case ROUND_START -> events.addAll(handleRoundStart());
            case PLAYER_TURN -> events.addAll(handlePlayerTurn());
            case TRUCO -> events.addAll(handleTrucoTurn());
            case ROUND_END -> events.addAll(handleRoundEnd());
            default -> { }
        }
        return events;
    }

    private List<GameEvent> handleRoundStart() {
        List<GameEvent> events = new ArrayList<>();
        if (this.players.size() < 2) {
            this.status = GameStatus.WAITING;
            return events;
        }

        if (this.round == null || this.round == 3) {
            this.cards = new ArrayList<>(Arrays.asList(Card.values()));
            Collections.shuffle(this.cards);
            for (Player player : this.players) {
                player.removeCards();
                for (int i = 0; i < 3 && !this.cards.isEmpty(); i++) {
                    player.addCard(this.cards.remove(0));
                }
            }
        }

        if (this.currentPlayerIndex == null || this.currentPlayerIndex < 0 || this.currentPlayerIndex >= this.players.size()) {
            this.currentPlayerIndex = 0;
        }

        this.playedCards = new LinkedHashMap<>();
        this.isTruco = false;
        this.trucoCallerIndex = -1;
        this.trucoPending = new HashSet<>();
        this.trucoAccepted = false;
        this.forcedWinnerIndex = null;
        this.time = SECONDS_PER_TURN;
        this.status = GameStatus.PLAYER_TURN;
        events.add(new GameEvent(GameEventType.START, toDTO()));
        return events;
    }

    private List<GameEvent> handlePlayerTurn() {
        List<GameEvent> events = new ArrayList<>();
        if (this.players.size() < 2) {
            this.status = GameStatus.WAITING;
            return events;
        }

        if (this.playedCards.size() >= this.players.size()) {
            this.status = GameStatus.ROUND_END;
            return events;
        }

        if (this.time != null && this.time <= 0) {
            Player player = this.players.get(this.currentPlayerIndex);
            if (!this.playedCards.containsKey(player.getUsername()) && !player.getCards().isEmpty()) {
                Card card = player.playCard(player.getCards().get(0));
                this.playedCards.put(player.getUsername(), card);
                events.add(new GameEvent(GameEventType.TIMEOUT, toDTO()));
            }
            advanceTurn();
            if (this.playedCards.size() >= this.players.size()) {
                this.status = GameStatus.ROUND_END;
            }
            return events;
        }

        this.time--;
        return events;
    }

    private List<GameEvent> handleTrucoTurn() {
        List<GameEvent> events = new ArrayList<>();
        if (this.time != null && this.time <= 0) {
            this.forcedWinnerIndex = this.trucoCallerIndex;
            this.status = GameStatus.ROUND_END;
            events.add(new GameEvent(GameEventType.TRUCO_DECLINED, toDTO()));
            return events;
        }

        this.time--;
        return events;
    }

    private List<GameEvent> handleRoundEnd() {
        List<GameEvent> events = new ArrayList<>();
        if (this.players.size() < 2) {
            this.status = GameStatus.WAITING;
            return events;
        }

        int winner;
        if (this.forcedWinnerIndex != null) {
            winner = clamp(this.forcedWinnerIndex);
            this.forcedWinnerIndex = null;
        } else if (this.playedCards.isEmpty()) {
            winner = clamp(this.currentPlayerIndex);
        } else {
            winner = -1;
            int best = -1;
            for (Map.Entry<String, Card> entry : this.playedCards.entrySet()) {
                int power = entry.getValue() == null ? -1 : entry.getValue().getPower();
                if (power > best) {
                    best = power;
                    winner = indexOfPlayer(entry.getKey());
                }
            }
            if (winner < 0) {
                winner = clamp(this.currentPlayerIndex);
            }
        }

        Player winnerPlayer = this.players.get(winner);
        int value = roundValue() * (Boolean.TRUE.equals(this.isTruco) ? 2 : 1);
        winnerPlayer.addPoints(value);
        this.winnerIndex = winner;
        this.currentPlayerIndex = winner;

        events.add(new GameEvent(GameEventType.END, toDTO()));

        if (winnerPlayer.getPoints() != null && winnerPlayer.getPoints() == WINNING_POINTS) {
            this.status = GameStatus.FINISHED;
            events.add(new GameEvent(GameEventType.FINISH, toDTO()));
            return events;
        }

        if (winnerPlayer.getPoints() != null && winnerPlayer.getPoints() > WINNING_POINTS) {
            winnerPlayer.setPoints(0);
        }

        this.round--;
        if (this.round <= 0) {
            this.round = 3;
        }

        this.status = GameStatus.ROUND_START;
        return events;
    }

    public void playCard(String username, Integer cardIndex) {
        if (this.status != GameStatus.PLAYER_TURN) {
            throw new GameException("You are not allowed to play this card now");
        }
        Player current = this.players.get(this.currentPlayerIndex);
        if (!current.getUsername().equals(username)) {
            throw new GameException("You are not allowed to play this card now");
        }
        if (cardIndex == null || cardIndex < 0 || cardIndex >= current.getCards().size()) {
            throw new GameException("Invalid card");
        }
        Card card = current.playCard(current.getCards().get(cardIndex));
        if (card == null) {
            throw new GameException("Invalid card");
        }
        this.playedCards.put(current.getUsername(), card);
        advanceTurn();
        if (this.playedCards.size() >= this.players.size()) {
            this.status = GameStatus.ROUND_END;
        }
    }

    public void callTruco(String username) {
        if (this.status != GameStatus.PLAYER_TURN) {
            throw new GameException("Truco is not allowed now");
        }
        if (Boolean.TRUE.equals(this.isTruco)) {
            throw new GameException("Truco was already accepted");
        }
        Player current = this.players.get(this.currentPlayerIndex);
        if (!current.getUsername().equals(username)) {
            throw new GameException("Truco is not allowed now");
        }
        int maxPoints = this.players.stream().mapToInt(Player::getPoints).max().orElse(0);
        if (maxPoints + roundValue() * 2 > WINNING_POINTS) {
            throw new GameException("Truco would exceed the limit");
        }
        this.trucoCallerIndex = this.currentPlayerIndex;
        this.trucoPending = new HashSet<>();
        for (Player player : this.players) {
            if (!player.getUsername().equals(username)) {
                this.trucoPending.add(player.getUsername());
            }
        }
        this.trucoAccepted = false;
        this.time = SECONDS_PER_TURN;
        this.status = GameStatus.TRUCO;
    }

    public void acceptTruco(String username) {
        if (this.status != GameStatus.TRUCO || !this.trucoPending.contains(username)) {
            throw new GameException("No truco pending");
        }
        this.trucoAccepted = true;
        this.isTruco = true;
        this.trucoPending = new HashSet<>();
        this.time = SECONDS_PER_TURN;
        this.status = GameStatus.PLAYER_TURN;
    }

    public void declineTruco(String username) {
        if (this.status != GameStatus.TRUCO || !this.trucoPending.contains(username)) {
            throw new GameException("No truco pending");
        }
        this.trucoPending.remove(username);
        if (Boolean.TRUE.equals(this.trucoAccepted)) {
            return;
        }
        if (this.trucoPending.isEmpty()) {
            this.forcedWinnerIndex = this.trucoCallerIndex;
            this.status = GameStatus.ROUND_END;
        }
    }

    private void advanceTurn() {
        int size = this.players.size();
        if (size == 0) {
            this.status = GameStatus.FINISHED;
            return;
        }
        for (int i = 0; i < size; i++) {
            this.currentPlayerIndex = (this.currentPlayerIndex + 1) % size;
            if (!this.playedCards.containsKey(this.players.get(this.currentPlayerIndex).getUsername())) {
                break;
            }
        }
        this.time = SECONDS_PER_TURN;
    }

    private int roundValue() {
        return this.round == null ? 3 : this.round;
    }

    private int indexOfPlayer(String username) {
        for (int i = 0; i < this.players.size(); i++) {
            if (this.players.get(i).getUsername().equals(username)) {
                return i;
            }
        }
        return -1;
    }

    private int clamp(int index) {
        return Math.max(0, Math.min(index, this.players.size() - 1));
    }

    public int countPlayers() {
        return this.players.size();
    }

    public void addPlayer(Player player) {
        if (this.players.size() >= MAX_PLAYERS) {
            throw new GameException("This room is full");
        }
        this.players.add(player);
    }

    public Player getPlayer(String username) {
        return this.players.stream().filter(p -> p.getUsername().equals(username)).findFirst().orElse(null);
    }

    public GameStatus getStatus() {
        return this.status;
    }

    public void removePlayer(String username) {
        int index = indexOfPlayer(username);
        if (index < 0) {
            return;
        }
        boolean wasTrucoCaller = this.trucoCallerIndex != null && this.trucoCallerIndex == index;
        this.players.remove(index);
        this.playedCards.remove(username);
        this.trucoPending.remove(username);
        this.winnerIndex = -1;

        if (this.players.size() < 2) {
            for (Player player : this.players) {
                player.setPoints(0);
                player.removeCards();
            }
            this.playedCards = new LinkedHashMap<>();
            this.round = 3;
            this.isTruco = false;
            this.trucoCallerIndex = -1;
            this.trucoPending = new HashSet<>();
            this.trucoAccepted = false;
            this.forcedWinnerIndex = null;
            this.status = GameStatus.WAITING;
            return;
        }

        if (this.trucoCallerIndex != null && this.trucoCallerIndex > index) {
            this.trucoCallerIndex--;
        }
        if (this.currentPlayerIndex != null && this.currentPlayerIndex >= this.players.size()) {
            this.currentPlayerIndex = 0;
        }
        this.time = SECONDS_PER_TURN;

        if (this.status == GameStatus.PLAYER_TURN && this.playedCards.size() >= this.players.size()) {
            this.status = GameStatus.ROUND_END;
        }

        if (this.status == GameStatus.TRUCO) {
            if (wasTrucoCaller) {
                this.isTruco = false;
                this.trucoCallerIndex = -1;
                this.trucoPending = new HashSet<>();
                this.trucoAccepted = false;
                this.status = GameStatus.PLAYER_TURN;
                return;
            }
            if (this.trucoCallerIndex != null && this.trucoCallerIndex >= this.players.size()) {
                this.trucoCallerIndex = 0;
            }
            if (!Boolean.TRUE.equals(this.trucoAccepted) && this.trucoPending.isEmpty()) {
                this.forcedWinnerIndex = this.trucoCallerIndex;
                this.status = GameStatus.ROUND_END;
            }
        }
    }

    public boolean isPlaying(String username) {
        return this.players.stream().anyMatch(player -> player.getUsername().equals(username));
    }

    public void start() {
        if (this.status == GameStatus.WAITING && this.players.size() >= 2) {
            this.round = 3;
            if (this.currentPlayerIndex == null) {
                this.currentPlayerIndex = 0;
            }
            this.status = GameStatus.ROUND_START;
        }
    }

    public String getGameId() {
        return this.gameId;
    }

    public String getOwner() {
        return this.owner;
    }
}

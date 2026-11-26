package me.dionclei.soviet_soldier.services;

import me.dionclei.soviet_soldier.documents.User;
import me.dionclei.soviet_soldier.domain.Game;
import me.dionclei.soviet_soldier.domain.GameEvent;
import me.dionclei.soviet_soldier.domain.Player;
import me.dionclei.soviet_soldier.domain.enums.Card;
import me.dionclei.soviet_soldier.domain.enums.GameEventType;
import me.dionclei.soviet_soldier.dto.GameResponse;
import me.dionclei.soviet_soldier.enums.GameStatus;
import me.dionclei.soviet_soldier.exceptions.GameException;
import me.dionclei.soviet_soldier.exceptions.NotFoundException;
import me.dionclei.soviet_soldier.services.interfaces.SovietGameHandler;
import me.dionclei.soviet_soldier.services.interfaces.UserService;
import org.springframework.stereotype.Service;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class GameHandler implements SovietGameHandler {

    private final UserService userService;

    private final Map<String, Game> games = new ConcurrentHashMap<>();

    private final Map<String, Sinks.Many<GameEvent>> gameSinks = new ConcurrentHashMap<>();

    private final Map<String, Disposable> gameLoops = new ConcurrentHashMap<>();

    private final AtomicInteger idGenerator = new AtomicInteger(0);

    public GameHandler(UserService userService) {
        this.userService = userService;
    }

    @Override
    public Mono<GameResponse> createGame(String owner) {
        return this.userService.findByUsername(owner)
                .switchIfEmpty(Mono.error(new NotFoundException("User not found")))
                .map(user -> {
                    String gameId = Integer.toString(this.idGenerator.incrementAndGet());
                    Game game = new Game(owner, gameId);
                    game.addPlayer(new Player(user));
                    this.games.put(gameId, game);
                    this.gameSinks.put(gameId, Sinks.many().multicast().directAllOrNothing());
                    return game.toDTO();
                });
    }

    @Override
    public Flux<GameResponse> listGames() {
        return Flux.fromIterable(this.games.values())
                .filter(game -> game.getStatus() == GameStatus.WAITING)
                .map(Game::toDTO);
    }

    @Override
    public Mono<GameResponse> getGame(String gameId, String username) {
        Game game = this.games.get(gameId);
        if (game == null) {
            return Mono.error(new NotFoundException("Game not found"));
        }
        return Mono.just(game.toDTO());
    }

    @Override
    public Mono<GameResponse> addPlayer(String gameId, User user) {
        Game game = this.games.get(gameId);
        if (game == null) {
            return Mono.error(new NotFoundException("Game not found"));
        }
        if (game.isPlaying(user.getUsername())) {
            return Mono.error(new GameException("You are already in this room"));
        }
        if (game.countPlayers() >= 4) {
            return Mono.error(new GameException("This room is full"));
        }
        if (game.getStatus() != GameStatus.WAITING) {
            return Mono.error(new GameException("Game is already playing"));
        }
        game.addPlayer(new Player(user));
        emit(gameId, new GameEvent(GameEventType.JOIN, game.toDTO()));
        return Mono.just(game.toDTO());
    }

    @Override
    public Mono<GameResponse> addPlayer(String gameId, String username) {
        return this.userService.findByUsername(username)
                .switchIfEmpty(Mono.error(new NotFoundException("User not found")))
                .flatMap(user -> addPlayer(gameId, user));
    }

    @Override
    public Mono<Void> removePlayer(String gameId, String username) {
        return this.userService.findByUsername(username)
                .flatMap(user -> removePlayer(gameId, user));
    }

    @Override
    public Mono<Void> removePlayer(String gameId, User user) {
        Game game = this.games.get(gameId);
        if (game == null) {
            return Mono.error(new NotFoundException("Game not found"));
        }
        game.removePlayer(user.getUsername());
        emit(gameId, new GameEvent(GameEventType.LEAVE, game.toDTO()));
        if (game.countPlayers() <= 0) {
            stopGameLoop(gameId);
        }
        return Mono.empty();
    }

    @Override
    public Flux<GameEvent> getGameStream(String gameId, String username) {
        Game game = this.games.get(gameId);
        if (game == null || !game.isPlaying(username)) {
            return Flux.error(new GameException("Invalid request"));
        }
        Sinks.Many<GameEvent> sink = this.gameSinks.get(gameId);
        if (sink == null) {
            return Flux.error(new GameException("Invalid request"));
        }
        return sink.asFlux();
    }

    @Override
    public Mono<Void> startGameLoop(String gameId, Game game) {
        if (this.gameLoops.containsKey(gameId)) {
            return Mono.empty();
        }
        Disposable disposable = Flux.interval(Duration.ofSeconds(1))
                .doOnNext(tick -> {
                    Game current = this.games.get(gameId);
                    if (current == null) {
                        return;
                    }
                    List<GameEvent> events = current.update();
                    for (GameEvent event : events) {
                        emit(gameId, event);
                    }
                    if (current.getStatus() == GameStatus.FINISHED) {
                        Disposable loop = this.gameLoops.remove(gameId);
                        if (loop != null) {
                            loop.dispose();
                        }
                    }
                })
                .subscribe();

        this.gameLoops.put(gameId, disposable);
        return Mono.empty();
    }

    @Override
    public Mono<Void> stopGameLoop(String gameId) {
        Disposable disposable = this.gameLoops.remove(gameId);
        if (disposable != null) {
            disposable.dispose();
        }

        Sinks.Many<GameEvent> sink = this.gameSinks.get(gameId);
        if (sink != null) {
            sink.tryEmitComplete();
        }
        this.gameSinks.remove(gameId);
        this.games.remove(gameId);
        return Mono.empty();
    }

    @Override
    public Mono<Void> startGame(String gameId, String username) {
        Game game = this.games.get(gameId);
        if (game == null) {
            return Mono.error(new NotFoundException("Game not found"));
        }
        if (!game.getOwner().equals(username)) {
            return Mono.error(new GameException("Only the owner can start the game"));
        }
        if (game.getStatus() != GameStatus.WAITING) {
            return Mono.error(new GameException("Game is already playing"));
        }
        if (game.countPlayers() < 2) {
            return Mono.error(new GameException("Insufficient players"));
        }
        game.start();
        for (GameEvent event : game.update()) {
            emit(gameId, event);
        }
        return startGameLoop(gameId, game);
    }

    @Override
    public Mono<Void> playCard(String gameId, String username, Integer cardIndex) {
        return Mono.fromRunnable(() -> {
            Game game = requirePlaying(gameId, username);
            game.playCard(username, cardIndex);
            emit(gameId, new GameEvent(GameEventType.PLAY, game.toDTO()));
        });
    }

    @Override
    public Mono<Void> callTruco(String gameId, String username) {
        return Mono.fromRunnable(() -> {
            Game game = requirePlaying(gameId, username);
            game.callTruco(username);
            emit(gameId, new GameEvent(GameEventType.TRUCO, game.toDTO()));
        });
    }

    @Override
    public Mono<Void> acceptTruco(String gameId, String username) {
        return Mono.fromRunnable(() -> {
            Game game = requirePlaying(gameId, username);
            game.acceptTruco(username);
            emit(gameId, new GameEvent(GameEventType.TRUCO_ACCEPTED, game.toDTO()));
        });
    }

    @Override
    public Mono<Void> declineTruco(String gameId, String username) {
        return Mono.fromRunnable(() -> {
            Game game = requirePlaying(gameId, username);
            game.declineTruco(username);
            emit(gameId, new GameEvent(GameEventType.TRUCO_DECLINED, game.toDTO()));
        });
    }

    @Override
    public Mono<List<Card>> getCards(String gameId, String username) {
        Game game = requirePlaying(gameId, username);
        return Mono.just(game.getPlayer(username).getCards());
    }

    private Game requirePlaying(String gameId, String username) {
        Game game = this.games.get(gameId);
        if (game == null) {
            throw new NotFoundException("Game not found");
        }
        if (!game.isPlaying(username)) {
            throw new GameException("Invalid request");
        }
        return game;
    }

    private void emit(String gameId, GameEvent event) {
        Sinks.Many<GameEvent> sink = this.gameSinks.get(gameId);
        if (sink != null) {
            sink.tryEmitNext(event);
        }
    }
}

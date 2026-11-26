package me.dionclei.soviet_soldier.dto;

import me.dionclei.soviet_soldier.domain.enums.Card;
import me.dionclei.soviet_soldier.enums.GameStatus;

import java.util.List;
import java.util.Map;

public record GameResponse(
        String gameId,
        List<PlayerResponse> players,
        String owner,
        Integer round,
        Boolean isTruco,
        Integer currentPlayerIndex,
        Map<String, Card> playedCards,
        GameStatus status,
        Integer time,
        Integer trucoCallerIndex,
        List<String> trucoPending,
        Integer winnerIndex
) {
}

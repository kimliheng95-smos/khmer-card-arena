package com.khmercardarena.khmercardarena.game;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.khmercardarena.khmercardarena.game.GameDtos.BetRequest;
import com.khmercardarena.khmercardarena.game.GameDtos.StartGameRequest;
import com.khmercardarena.khmercardarena.game.GameDtos.TienLenPlayRequest;

@RestController
@RequestMapping("/api/games")
public class GameController {

    private final GameService gameService;

    public GameController(GameService gameService) {
        this.gameService = gameService;
    }

    // Host starts the room's game (Baccarat, Pok Deng, Tien Len, or Dice)
    @PostMapping("/{roomId}/start")
    public Object start(
            @PathVariable Long roomId,
            @RequestBody(required = false) StartGameRequest request,
            Authentication authentication) {
        boolean fillBots = request == null || request.fillBots();
        return gameService.startGame(authentication.getName(), roomId, fillBots);
    }

    // Host stops the game and returns the room to the waiting state
    @PostMapping("/{roomId}/stop")
    public void stop(@PathVariable Long roomId, Authentication authentication) {
        gameService.stopGame(authentication.getName(), roomId);
    }

    // Place a bet (Baccarat or Dice)
    @PostMapping("/{roomId}/bet")
    public Object bet(
            @PathVariable Long roomId,
            @RequestBody(required = false) BetRequest request,
            Authentication authentication) {
        if (request == null) {
            return gameService.placeBet(authentication.getName(), roomId, null, 0);
        }
        return gameService.placeBet(authentication.getName(), roomId, request.betType(), request.amount());
    }

    // Remove all of my bets for the current round (Baccarat or Dice)
    @PostMapping("/{roomId}/clear-bets")
    public Object clearBets(@PathVariable Long roomId, Authentication authentication) {
        return gameService.clearBets(authentication.getName(), roomId);
    }

    // Player marks ready; if all seated humans are ready, the round deals/rolls immediately
    @PostMapping("/{roomId}/ready")
    public Object ready(@PathVariable Long roomId, Authentication authentication) {
        return gameService.markReady(authentication.getName(), roomId);
    }

    // Host deals/resolves immediately without waiting for the timer
    @PostMapping("/{roomId}/deal")
    public Object dealNow(@PathVariable Long roomId, Authentication authentication) {
        return gameService.dealNow(authentication.getName(), roomId);
    }

    // Tien Len: play a card combination on your turn
    @PostMapping("/{roomId}/tienlen/play")
    public Object tienLenPlay(
            @PathVariable Long roomId,
            @RequestBody(required = false) TienLenPlayRequest request,
            Authentication authentication) {
        return gameService.tienLenPlay(
                authentication.getName(),
                roomId,
                request == null ? null : request.cards());
    }

    // Tien Len: pass on the current trick
    @PostMapping("/{roomId}/tienlen/pass")
    public Object tienLenPass(@PathVariable Long roomId, Authentication authentication) {
        return gameService.tienLenPass(authentication.getName(), roomId);
    }

    // Pok Deng: draw a 3rd card
    @PostMapping("/{roomId}/pokdeng/hit")
    public Object pokDengHit(@PathVariable Long roomId, Authentication authentication) {
        return gameService.pokDengHit(authentication.getName(), roomId);
    }

    // Pok Deng: stand with current cards
    @PostMapping("/{roomId}/pokdeng/stand")
    public Object pokDengStand(@PathVariable Long roomId, Authentication authentication) {
        return gameService.pokDengStand(authentication.getName(), roomId);
    }

    // Current table state (used on page load / reconnect)
    @GetMapping("/{roomId}/state")
    public Object state(@PathVariable Long roomId, Authentication authentication) {
        return gameService.getState(authentication.getName(), roomId);
    }
}

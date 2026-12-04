package com.khmercardarena.khmercardarena.game;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.khmercardarena.khmercardarena.game.DiceEngine.DiceBet;
import com.khmercardarena.khmercardarena.game.GameDtos.CardRef;
import com.khmercardarena.khmercardarena.game.GameDtos.GameState;
import com.khmercardarena.khmercardarena.game.GameTable.HumanInfo;
import com.khmercardarena.khmercardarena.game.GameTable.SeatResult;
import com.khmercardarena.khmercardarena.room.Room;
import com.khmercardarena.khmercardarena.room.RoomEventPublisher;
import com.khmercardarena.khmercardarena.room.RoomPlayer;
import com.khmercardarena.khmercardarena.room.RoomPlayerRepository;
import com.khmercardarena.khmercardarena.room.RoomRepository;
import com.khmercardarena.khmercardarena.user.User;
import com.khmercardarena.khmercardarena.user.UserRepository;

import jakarta.annotation.PreDestroy;

/**
 * Runs server-authoritative loops for every active room table:
 * Baccarat, Dice (Sic Bo), Tien Len (13-card PvP), and Pok Deng (3-card PvP).
 */
@Service
public class GameService {

    private static final Logger log = LoggerFactory.getLogger(GameService.class);

    @Value("${game.bet-millis:20000}")
    private long betMillis = 20_000;

    @Value("${game.result-millis:10000}")
    private long resultMillis = 10_000;

    @Value("${game.turn-millis:25000}")
    private long turnMillis = 25_000;

    @Value("${game.bot-delay-millis:900}")
    private long botDelayMillis = 900;

    /** Betting tables close after this many rounds in a row without any human bet. */
    public static final int IDLE_ROUND_LIMIT = 5;

    private final RoomRepository roomRepository;
    private final RoomPlayerRepository roomPlayerRepository;
    private final UserRepository userRepository;
    private final GameSettlementService settlementService;
    private final SimpMessagingTemplate messagingTemplate;
    private final RoomEventPublisher roomEvents;

    private final ConcurrentHashMap<Long, RoomGame> tables = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, ScheduledFuture<?>> timers = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "game-scheduler");
        thread.setDaemon(true);
        return thread;
    });

    public GameService(
            RoomRepository roomRepository,
            RoomPlayerRepository roomPlayerRepository,
            UserRepository userRepository,
            GameSettlementService settlementService,
            SimpMessagingTemplate messagingTemplate,
            RoomEventPublisher roomEvents) {
        this.roomRepository = roomRepository;
        this.roomPlayerRepository = roomPlayerRepository;
        this.userRepository = userRepository;
        this.settlementService = settlementService;
        this.messagingTemplate = messagingTemplate;
        this.roomEvents = roomEvents;
    }

    @PreDestroy
    void shutdown() {
        scheduler.shutdownNow();
    }

    /** Games live in memory, so after a restart any room still marked PLAYING is reset. */
    @EventListener(ApplicationReadyEvent.class)
    void resetStaleRooms() {
        for (Room room : roomRepository.findAll()) {
            if ("PLAYING".equals(room.getStatus())) {
                room.setStatus("WAITING");
                roomRepository.save(room);
            }
        }
    }

    // ------------------------------------------------------------ commands

    public Object startGame(String username, Long roomId, boolean fillBots) {
        Room room = findRoom(roomId);
        if (!room.getHost().getUsername().equals(username)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the host can start the game");
        }
        if ("FINISHED".equals(room.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Room is closed");
        }
        List<HumanInfo> humans = loadHumans(roomId);
        if (humans.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No players in room");
        }

        GameType type = GameType.parse(room.getGameType());
        if ((type == GameType.TIEN_LEN || type == GameType.POK_DENG) && !fillBots && humans.size() < 2) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Need at least 2 players (or enable bots) to play " + type.name());
        }

        RoomGame table = switch (type) {
            case BACCARAT -> new GameTable(roomId, fillBots);
            case DICE -> new DiceTable(roomId, fillBots);
            case TIEN_LEN -> new TienLenTable(roomId, fillBots);
            case POK_DENG -> new PokDengTable(roomId, fillBots);
        };

        if (tables.putIfAbsent(roomId, table) != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Game already running");
        }

        room.setStatus("PLAYING");
        roomRepository.save(room);
        roomEvents.publish(roomId, "GAME_STARTED", "PLAYING");

        switch (type) {
            case BACCARAT -> beginBaccaratRound((GameTable) table);
            case DICE -> beginDiceRound((DiceTable) table);
            case TIEN_LEN -> beginTienLenRound((TienLenTable) table);
            case POK_DENG -> beginPokDengRound((PokDengTable) table);
        }

        User host = findUser(username);
        return table.snapshotFor(host.getId(), System.currentTimeMillis());
    }

    public void stopGame(String username, Long roomId) {
        Room room = findRoom(roomId);
        if (!room.getHost().getUsername().equals(username)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the host can stop the game");
        }
        stopTable(roomId, "The host ended the game", "WAITING");
    }

    public Object getState(String username, Long roomId) {
        User user = findUser(username);
        if (!roomPlayerRepository.existsByRoomIdAndUserIdAndLeftAtIsNull(roomId, user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not in this room");
        }
        RoomGame table = tables.get(roomId);
        if (table == null) {
            Room room = findRoom(roomId);
            String gt = room.getGameType() == null ? GameType.BACCARAT.name() : room.getGameType();
            return new GameState(roomId, gt, "NOT_STARTED", 0, 0, 0, System.currentTimeMillis(),
                    GameTable.MIN_BET, GameTable.MAX_BET, 0, List.of(), null, List.of(), "");
        }
        return table.snapshotFor(user.getId(), System.currentTimeMillis());
    }

    // ------------------------------------------------------------ Baccarat & Dice bets

    public Object placeBet(String username, Long roomId, String betType, long amount) {
        RoomGame table = requireTable(roomId);
        User user = findUser(username);
        try {
            if (table instanceof GameTable baccarat) {
                BetType type;
                try {
                    type = BetType.valueOf(betType == null ? "" : betType.toUpperCase());
                } catch (IllegalArgumentException e) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown bet type");
                }
                synchronized (baccarat) {
                    baccarat.placeBet(user.getId(), type, amount);
                    broadcast(baccarat);
                    return baccarat.snapshotFor(user.getId(), System.currentTimeMillis());
                }
            }
            if (table instanceof DiceTable dice) {
                DiceBet type;
                try {
                    type = DiceBet.valueOf(betType == null ? "" : betType.toUpperCase());
                } catch (IllegalArgumentException e) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown dice bet type");
                }
                synchronized (dice) {
                    dice.placeBet(user.getId(), type, amount);
                    broadcast(dice);
                    return dice.snapshotFor(user.getId(), System.currentTimeMillis());
                }
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Betting is not supported for this game");
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    public Object clearBets(String username, Long roomId) {
        RoomGame table = requireTable(roomId);
        User user = findUser(username);
        try {
            if (table instanceof GameTable baccarat) {
                synchronized (baccarat) {
                    baccarat.clearBets(user.getId());
                    broadcast(baccarat);
                    return baccarat.snapshotFor(user.getId(), System.currentTimeMillis());
                }
            }
            if (table instanceof DiceTable dice) {
                synchronized (dice) {
                    dice.clearBets(user.getId());
                    broadcast(dice);
                    return dice.snapshotFor(user.getId(), System.currentTimeMillis());
                }
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Betting is not supported for this game");
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    public Object markReady(String username, Long roomId) {
        RoomGame table = requireTable(roomId);
        User user = findUser(username);
        try {
            if (table instanceof GameTable baccarat) {
                boolean allReady;
                synchronized (baccarat) {
                    allReady = baccarat.markReady(user.getId());
                    if (!allReady) {
                        broadcast(baccarat);
                        return baccarat.snapshotFor(user.getId(), System.currentTimeMillis());
                    }
                }
                closeBaccaratRound(baccarat);
                return baccarat.snapshotFor(user.getId(), System.currentTimeMillis());
            }
            if (table instanceof DiceTable dice) {
                boolean allReady;
                synchronized (dice) {
                    allReady = dice.markReady(user.getId());
                    if (!allReady) {
                        broadcast(dice);
                        return dice.snapshotFor(user.getId(), System.currentTimeMillis());
                    }
                }
                closeDiceRound(dice);
                return dice.snapshotFor(user.getId(), System.currentTimeMillis());
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ready is not supported for this game");
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    public Object dealNow(String username, Long roomId) {
        Room room = findRoom(roomId);
        if (!room.getHost().getUsername().equals(username)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the host can deal early");
        }
        RoomGame table = requireTable(roomId);
        User host = findUser(username);
        if (table instanceof GameTable baccarat) {
            if (baccarat.phase() != GameTable.Phase.BETTING) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Betting is closed");
            }
            closeBaccaratRound(baccarat);
            return baccarat.snapshotFor(host.getId(), System.currentTimeMillis());
        }
        if (table instanceof DiceTable dice) {
            if (dice.phase() != DiceTable.Phase.BETTING) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Betting is closed");
            }
            closeDiceRound(dice);
            return dice.snapshotFor(host.getId(), System.currentTimeMillis());
        }
        if (table instanceof PokDengTable pok) {
            if (pok.phase() != PokDengTable.Phase.ACTION) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Round is not in action phase");
            }
            closePokDengRound(pok);
            return pok.snapshotFor(host.getId(), System.currentTimeMillis());
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Deal now is not supported for this game");
    }

    // ------------------------------------------------------------ Tien Len actions

    public Object tienLenPlay(String username, Long roomId, List<CardRef> cardRefs) {
        RoomGame raw = requireTable(roomId);
        if (!(raw instanceof TienLenTable table)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a Tien Len table");
        }
        User user = findUser(username);
        List<Card> cards;
        try {
            cards = cardRefs == null ? List.of() : cardRefs.stream().map(CardRef::toCard).toList();
            List<SeatResult> results = table.playCards(
                    user.getId(), cards, System.currentTimeMillis(), turnMillis, resultMillis);
            handleTienLenAfterMove(table, results);
            return table.snapshotFor(user.getId(), System.currentTimeMillis());
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    public Object tienLenPass(String username, Long roomId) {
        RoomGame raw = requireTable(roomId);
        if (!(raw instanceof TienLenTable table)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a Tien Len table");
        }
        User user = findUser(username);
        try {
            table.pass(user.getId(), System.currentTimeMillis(), turnMillis);
            handleTienLenAfterMove(table, null);
            return table.snapshotFor(user.getId(), System.currentTimeMillis());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    // ------------------------------------------------------------ Pok Deng actions

    public Object pokDengHit(String username, Long roomId) {
        RoomGame raw = requireTable(roomId);
        if (!(raw instanceof PokDengTable table)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a Pok Deng table");
        }
        User user = findUser(username);
        try {
            boolean allStood;
            synchronized (table) {
                allStood = table.hit(user.getId());
                if (!allStood) {
                    broadcast(table);
                    return table.snapshotFor(user.getId(), System.currentTimeMillis());
                }
            }
            closePokDengRound(table);
            return table.snapshotFor(user.getId(), System.currentTimeMillis());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    public Object pokDengStand(String username, Long roomId) {
        RoomGame raw = requireTable(roomId);
        if (!(raw instanceof PokDengTable table)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a Pok Deng table");
        }
        User user = findUser(username);
        try {
            boolean allStood;
            synchronized (table) {
                allStood = table.stand(user.getId());
                if (!allStood) {
                    broadcast(table);
                    return table.snapshotFor(user.getId(), System.currentTimeMillis());
                }
            }
            closePokDengRound(table);
            return table.snapshotFor(user.getId(), System.currentTimeMillis());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    // ------------------------------------------------------------ membership sync

    /** Called when someone joins or leaves a room so the table seats stay in sync. */
    public void onMembershipChanged(Long roomId) {
        RoomGame table = tables.get(roomId);
        if (table == null) {
            return;
        }
        List<HumanInfo> humans = loadHumans(roomId);
        if (humans.isEmpty()) {
            stopTable(roomId, "All players left", null);
            return;
        }
        Room room = findRoom(roomId);
        table.syncSeats(humans, room.getMaxPlayers());

        if ((table instanceof TienLenTable tl && tl.phase() == TienLenTable.Phase.PLAYING)
                || (table instanceof PokDengTable pd && pd.phase() == PokDengTable.Phase.ACTION)) {
            int seats = table instanceof TienLenTable tl
                    ? ((TienLenTable.TienLenState) tl.snapshotFor(null, System.currentTimeMillis())).seats().size()
                    : ((PokDengTable.PokDengState) ((PokDengTable) table).snapshotFor(null, System.currentTimeMillis())).seats().size();
            if (seats < 2) {
                stopTable(roomId, "Not enough players remaining", "WAITING");
                return;
            }
        }

        broadcast(table);
        if (table instanceof TienLenTable tl && tl.isBotTurn()) {
            schedule(roomId, () -> stepTienLenAutomated(tl), botDelayMillis);
        }
    }

    // ------------------------------------------------------------ Baccarat loop

    private void beginBaccaratRound(GameTable table) {
        Long roomId = table.roomId();
        if (tables.get(roomId) != table) {
            return;
        }
        try {
            List<HumanInfo> humans = loadHumans(roomId);
            if (humans.isEmpty()) {
                stopTable(roomId, "All players left", "FINISHED");
                return;
            }
            if (table.idleRounds() >= IDLE_ROUND_LIMIT) {
                stopTable(roomId, "Table closed because nobody was betting", "WAITING");
                return;
            }
            table.syncSeats(humans, findRoom(roomId).getMaxPlayers());
            table.beginBetting(System.currentTimeMillis(), betMillis);
            broadcast(table);
            schedule(roomId, () -> closeBaccaratRound(table), betMillis);
        } catch (Exception e) {
            log.error("Failed to begin baccarat round for room {}", roomId, e);
            schedule(roomId, () -> beginBaccaratRound(table), 3_000);
        }
    }

    private void closeBaccaratRound(GameTable table) {
        Long roomId = table.roomId();
        if (tables.get(roomId) != table) {
            return;
        }
        try {
            List<SeatResult> results = table.closeBetting(System.currentTimeMillis(), resultMillis);
            if (results == null) {
                return;
            }
            for (SeatResult result : results) {
                if (result.hadBet()) {
                    long chips = settlementService.apply(result.userId(), result.net());
                    table.setChips(result.userId(), chips);
                }
            }
            broadcast(table);
        } catch (Exception e) {
            log.error("Failed to close baccarat round for room {}", roomId, e);
        }
        schedule(roomId, () -> beginBaccaratRound(table), resultMillis);
    }

    // ------------------------------------------------------------ Dice loop

    private void beginDiceRound(DiceTable table) {
        Long roomId = table.roomId();
        if (tables.get(roomId) != table) {
            return;
        }
        try {
            List<HumanInfo> humans = loadHumans(roomId);
            if (humans.isEmpty()) {
                stopTable(roomId, "All players left", "FINISHED");
                return;
            }
            if (table.idleRounds() >= IDLE_ROUND_LIMIT) {
                stopTable(roomId, "Table closed because nobody was betting", "WAITING");
                return;
            }
            table.syncSeats(humans, findRoom(roomId).getMaxPlayers());
            table.beginBetting(System.currentTimeMillis(), betMillis);
            broadcast(table);
            schedule(roomId, () -> closeDiceRound(table), betMillis);
        } catch (Exception e) {
            log.error("Failed to begin dice round for room {}", roomId, e);
            schedule(roomId, () -> beginDiceRound(table), 3_000);
        }
    }

    private void closeDiceRound(DiceTable table) {
        Long roomId = table.roomId();
        if (tables.get(roomId) != table) {
            return;
        }
        try {
            List<SeatResult> results = table.closeBetting(System.currentTimeMillis(), resultMillis);
            if (results == null) {
                return;
            }
            for (SeatResult result : results) {
                if (result.hadBet()) {
                    long chips = settlementService.apply(result.userId(), result.net());
                    table.setChips(result.userId(), chips);
                }
            }
            broadcast(table);
        } catch (Exception e) {
            log.error("Failed to close dice round for room {}", roomId, e);
        }
        schedule(roomId, () -> beginDiceRound(table), resultMillis);
    }

    // ------------------------------------------------------------ Tien Len loop

    private void beginTienLenRound(TienLenTable table) {
        Long roomId = table.roomId();
        if (tables.get(roomId) != table) {
            return;
        }
        try {
            List<HumanInfo> humans = loadHumans(roomId);
            if (humans.isEmpty()) {
                stopTable(roomId, "All players left", "FINISHED");
                return;
            }
            table.syncSeats(humans, findRoom(roomId).getMaxPlayers());
            table.startRound(System.currentTimeMillis(), turnMillis);
            broadcast(table);
            scheduleNextTienLenStep(table);
        } catch (IllegalStateException e) {
            stopTable(roomId, e.getMessage(), "WAITING");
        } catch (Exception e) {
            log.error("Failed to begin Tien Len round for room {}", roomId, e);
            schedule(roomId, () -> beginTienLenRound(table), 3_000);
        }
    }

    private void handleTienLenAfterMove(TienLenTable table, List<SeatResult> results) {
        if (results != null) {
            for (SeatResult result : results) {
                if (result.hadBet()) {
                    long chips = settlementService.apply(result.userId(), result.net());
                    table.setChips(result.userId(), chips);
                }
            }
            broadcast(table);
            schedule(table.roomId(), () -> beginTienLenRound(table), resultMillis);
        } else {
            broadcast(table);
            scheduleNextTienLenStep(table);
        }
    }

    private void scheduleNextTienLenStep(TienLenTable table) {
        if (table.phase() != TienLenTable.Phase.PLAYING) {
            return;
        }
        long delay = table.isBotTurn() ? botDelayMillis : turnMillis;
        schedule(table.roomId(), () -> stepTienLenAutomated(table), delay);
    }

    private void stepTienLenAutomated(TienLenTable table) {
        Long roomId = table.roomId();
        if (tables.get(roomId) != table) {
            return;
        }
        try {
            List<SeatResult> results = table.stepAutomatedTurn(
                    System.currentTimeMillis(), turnMillis, resultMillis);
            handleTienLenAfterMove(table, results);
        } catch (Exception e) {
            log.error("Failed Tien Len automated step for room {}", roomId, e);
        }
    }

    // ------------------------------------------------------------ Pok Deng loop

    private void beginPokDengRound(PokDengTable table) {
        Long roomId = table.roomId();
        if (tables.get(roomId) != table) {
            return;
        }
        try {
            List<HumanInfo> humans = loadHumans(roomId);
            if (humans.isEmpty()) {
                stopTable(roomId, "All players left", "FINISHED");
                return;
            }
            table.syncSeats(humans, findRoom(roomId).getMaxPlayers());
            boolean allStood = table.startRound(System.currentTimeMillis(), betMillis);
            if (allStood) {
                closePokDengRound(table);
            } else {
                broadcast(table);
                schedule(roomId, () -> closePokDengRound(table), betMillis);
            }
        } catch (IllegalStateException e) {
            stopTable(roomId, e.getMessage(), "WAITING");
        } catch (Exception e) {
            log.error("Failed to begin Pok Deng round for room {}", roomId, e);
            schedule(roomId, () -> beginPokDengRound(table), 3_000);
        }
    }

    private void closePokDengRound(PokDengTable table) {
        Long roomId = table.roomId();
        if (tables.get(roomId) != table) {
            return;
        }
        try {
            List<SeatResult> results = table.showdown(System.currentTimeMillis(), resultMillis);
            if (results == null) {
                return;
            }
            for (SeatResult result : results) {
                if (result.hadBet()) {
                    long chips = settlementService.apply(result.userId(), result.net());
                    table.setChips(result.userId(), chips);
                }
            }
            broadcast(table);
        } catch (Exception e) {
            log.error("Failed to close Pok Deng round for room {}", roomId, e);
        }
        schedule(roomId, () -> beginPokDengRound(table), resultMillis);
    }

    // ------------------------------------------------------------ scheduler & broadcast

    private void schedule(Long roomId, Runnable task, long delayMillis) {
        ScheduledFuture<?> future = scheduler.schedule(task, delayMillis, TimeUnit.MILLISECONDS);
        ScheduledFuture<?> previous = timers.put(roomId, future);
        if (previous != null && previous != future) {
            previous.cancel(false);
        }
    }

    private void stopTable(Long roomId, String reason, String roomStatus) {
        RoomGame table = tables.remove(roomId);
        if (table == null) {
            return;
        }
        ScheduledFuture<?> timer = timers.remove(roomId);
        if (timer != null) {
            timer.cancel(false);
        }
        table.end(reason);
        broadcast(table);

        if (roomStatus != null) {
            roomRepository.findById(roomId).ifPresent(room -> {
                room.setStatus(roomStatus);
                roomRepository.save(room);
            });
            roomEvents.publish(roomId, "GAME_STOPPED", roomStatus);
        }
    }

    private void broadcast(RoomGame table) {
        long now = System.currentTimeMillis();
        synchronized (table) {
            Object publicState = table.snapshotFor(null, now);
            messagingTemplate.convertAndSend("/topic/room/" + table.roomId() + "/game", publicState);
            if (table.hasHiddenHands()) {
                for (HumanInfo human : loadHumans(table.roomId())) {
                    Object privateState = table.snapshotFor(human.userId(), now);
                    messagingTemplate.convertAndSend(
                            "/topic/room/" + table.roomId() + "/player/" + human.userId(),
                            privateState);
                }
            }
        }
    }

    private List<HumanInfo> loadHumans(Long roomId) {
        return roomPlayerRepository.findByRoomIdAndLeftAtIsNull(roomId).stream()
                .map(RoomPlayer::getUser)
                .map(u -> new HumanInfo(
                        u.getId(),
                        u.getUsername(),
                        u.getDisplayName() == null || u.getDisplayName().isBlank()
                                ? u.getUsername()
                                : u.getDisplayName(),
                        u.getChips()))
                .toList();
    }

    private RoomGame requireTable(Long roomId) {
        RoomGame table = tables.get(roomId);
        if (table == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Game has not started");
        }
        return table;
    }

    private Room findRoom(Long roomId) {
        return roomRepository.findById(roomId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Room not found"));
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}

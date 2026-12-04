package com.khmercardarena.khmercardarena.room;

import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import com.khmercardarena.khmercardarena.game.GameDtos.ChatMessage;
import com.khmercardarena.khmercardarena.game.GameService;
import com.khmercardarena.khmercardarena.game.GameType;
import com.khmercardarena.khmercardarena.user.User;
import com.khmercardarena.khmercardarena.user.UserRepository;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

@Service
public class RoomService {

    private static final List<String> JOINABLE_STATUSES = List.of("WAITING", "PLAYING");

    private final RoomRepository roomRepository;
    private final RoomPlayerRepository roomPlayerRepository;
    private final UserRepository userRepository;
    private final GameService gameService;
    private final RoomEventPublisher roomEvents;
    private final SimpMessagingTemplate messagingTemplate;
    private final Random random = new SecureRandom();

    public RoomService(
            RoomRepository roomRepository,
            RoomPlayerRepository roomPlayerRepository,
            UserRepository userRepository,
            GameService gameService,
            RoomEventPublisher roomEvents,
            SimpMessagingTemplate messagingTemplate) {

        this.roomRepository = roomRepository;
        this.roomPlayerRepository = roomPlayerRepository;
        this.userRepository = userRepository;
        this.gameService = gameService;
        this.roomEvents = roomEvents;
        this.messagingTemplate = messagingTemplate;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    // 1. Create Private or Public Room
    @Transactional
    public Room createRoom(String username, String roomType) {
        return createRoom(username, roomType, 6, GameType.BACCARAT.name());
    }

    @Transactional
    public Room createRoom(String username, String roomType, int maxPlayers) {
        return createRoom(username, roomType, maxPlayers, GameType.BACCARAT.name());
    }

    @Transactional
    public Room createRoom(String username, String roomType, int maxPlayers, String rawGameType) {

        User host = findUser(username);

        if (!"PRIVATE".equals(roomType) && !"PUBLIC".equals(roomType)) {
            throw bad("Invalid room type");
        }

        GameType parsedGame;
        try {
            parsedGame = GameType.parse(rawGameType);
        } catch (IllegalArgumentException e) {
            throw bad(e.getMessage());
        }

        int maxAllowed = parsedGame.maxAllowedPlayers();
        if (maxPlayers < 2 || maxPlayers > maxAllowed) {
            throw bad("Max players for " + parsedGame.name() + " must be between 2 and " + maxAllowed);
        }

        Room room = new Room();

        room.setRoomCode(generateRoomCode());
        room.setHost(host);
        room.setRoomType(roomType);
        room.setGameType(parsedGame.name());
        room.setMaxPlayers(maxPlayers);
        room.setStatus("WAITING");

        Room savedRoom = roomRepository.save(room);

        RoomPlayer player = new RoomPlayer();
        player.setRoom(savedRoom);
        player.setUser(host);
        player.setHost(true);

        roomPlayerRepository.save(player);

        return savedRoom;
    }

    // 2. Generate Unique Room Code
    private String generateRoomCode() {

        String characters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

        String code;

        do {
            StringBuilder builder = new StringBuilder();

            for (int i = 0; i < 6; i++) {
                builder.append(characters.charAt(
                        random.nextInt(characters.length())));
            }

            code = builder.toString();

        } while (roomRepository.existsByRoomCode(code));

        return code;
    }

    // 3. Join Private Room
    @Transactional
    public Room joinPrivateRoom(String username, String roomCode) {

        User user = findUser(username);

        Room room = roomRepository.findByRoomCode(roomCode == null ? "" : roomCode.trim().toUpperCase())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Room not found"));

        if (!"PRIVATE".equals(room.getRoomType())) {
            throw bad("This is not a private room");
        }

        return join(user, room);
    }

    // 4. Join Public Room
    @Transactional
    public Room joinPublicRoom(String username, Long roomId) {

        User user = findUser(username);

        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Room not found"));

        if (!"PUBLIC".equals(room.getRoomType())) {
            throw bad("This is not a public room");
        }

        return join(user, room);
    }

    private Room join(User user, Room room) {

        if (!JOINABLE_STATUSES.contains(room.getStatus())) {
            throw bad("Room is not available");
        }

        // Already joined: just return the room
        if (roomPlayerRepository.existsByRoomIdAndUserIdAndLeftAtIsNull(
                room.getId(), user.getId())) {
            return room;
        }

        long playerCount = roomPlayerRepository
                .countByRoomIdAndLeftAtIsNull(room.getId());

        if (playerCount >= room.getMaxPlayers()) {
            throw bad("Room is full");
        }

        RoomPlayer player = new RoomPlayer();
        player.setRoom(room);
        player.setUser(user);
        player.setHost(false);

        roomPlayerRepository.save(player);

        syncMembershipAfterCommit(room.getId());
        roomEvents.publish(room.getId(), "PLAYERS_CHANGED", room.getStatus());

        return room;
    }

    // 5. Get All Public Rooms (waiting for players or already playing, with free seats)
    public List<Room> getPublicRooms() {

        return roomRepository.findByRoomTypeAndStatusIn("PUBLIC", JOINABLE_STATUSES)
                .stream()
                .filter(room -> roomPlayerRepository
                        .countByRoomIdAndLeftAtIsNull(room.getId()) < room.getMaxPlayers())
                .toList();
    }

    // 5b. Get Active Rooms for Current User
    public List<Room> getMyRooms(String username) {
        User user = findUser(username);
        return roomPlayerRepository.findByUserIdAndLeftAtIsNull(user.getId())
                .stream()
                .map(RoomPlayer::getRoom)
                .filter(room -> !"FINISHED".equals(room.getStatus()))
                .toList();
    }

    // Get Room Detail by ID
    public Room getRoomById(Long roomId) {

        return roomRepository.findById(roomId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Room not found"));
    }

    // 6. Get Players in Room
    public List<RoomPlayer> getRoomPlayers(Long roomId) {

        return roomPlayerRepository.findByRoomIdAndLeftAtIsNull(roomId);
    }

    // 7. Leave Room
    @Transactional
    public void leaveRoom(String username, Long roomId) {

        User user = findUser(username);

        RoomPlayer player = roomPlayerRepository
                .findByRoomIdAndUserIdAndLeftAtIsNull(roomId, user.getId())
                .orElseThrow(() -> bad("Player not found in room"));

        player.setLeftAt(LocalDateTime.now());
        roomPlayerRepository.save(player);

        Room room = getRoomById(roomId);
        List<RoomPlayer> remaining = roomPlayerRepository.findByRoomIdAndLeftAtIsNull(roomId);

        if (remaining.isEmpty()) {
            room.setStatus("FINISHED");
            roomRepository.save(room);
        } else if (player.isHost()) {
            // Hand the host role to the player who has been in the room the longest
            RoomPlayer newHost = remaining.stream()
                    .min(Comparator.comparing(RoomPlayer::getJoinedAt))
                    .orElseThrow();
            player.setHost(false);
            roomPlayerRepository.save(player);
            newHost.setHost(true);
            roomPlayerRepository.save(newHost);
            room.setHost(newHost.getUser());
            roomRepository.save(room);
        }

        syncMembershipAfterCommit(roomId);
        roomEvents.publish(roomId, "PLAYERS_CHANGED", room.getStatus());
    }

    // 8. Room / Table Live Chat
    public ChatMessage sendChat(String username, Long roomId, String text) {
        User user = findUser(username);
        if (!roomPlayerRepository.existsByRoomIdAndUserIdAndLeftAtIsNull(roomId, user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not in this room");
        }
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) {
            throw bad("Message cannot be empty");
        }
        if (trimmed.length() > 200) {
            trimmed = trimmed.substring(0, 200);
        }
        String displayName = user.getDisplayName() == null || user.getDisplayName().isBlank()
                ? user.getUsername()
                : user.getDisplayName();
        ChatMessage msg = new ChatMessage(
                user.getId(),
                user.getUsername(),
                displayName,
                trimmed,
                System.currentTimeMillis());
        messagingTemplate.convertAndSend("/topic/room/" + roomId + "/chat", msg);
        return msg;
    }

    private void syncMembershipAfterCommit(Long roomId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    gameService.onMembershipChanged(roomId);
                }
            });
        } else {
            gameService.onMembershipChanged(roomId);
        }
    }
}

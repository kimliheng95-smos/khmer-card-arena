
package com.khmercardarena.khmercardarena.room;

import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;

import com.khmercardarena.khmercardarena.game.GameDtos.ChatMessage;
import com.khmercardarena.khmercardarena.game.GameDtos.ChatRequest;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomService roomService;
    private final RoomPlayerRepository roomPlayerRepository;

    public RoomController(
            RoomService roomService,
            RoomPlayerRepository roomPlayerRepository) {

        this.roomService = roomService;
        this.roomPlayerRepository = roomPlayerRepository;
    }

    // Request DTOs
    public record CreateRoomRequest(String roomType, Integer maxPlayers, String gameType) {
    }

    public record JoinPrivateRoomRequest(String roomCode) {
    }

    // Response DTOs
    public record RoomResponse(
            Long roomId,
            String roomCode,
            String roomType,
            String gameType,
            String status,
            int maxPlayers,
            long currentPlayers,
            String hostName) {
    }

    public record PlayerResponse(
            Long userId,
            String username,
            String displayName,
            boolean isHost,
            LocalDateTime joinedAt) {
    }

    // 1. Create Private or Public Room
    @PostMapping("/create")
    public RoomResponse createRoom(
            @RequestBody CreateRoomRequest request,
            Authentication authentication) {

        String roomType = request == null || request.roomType() == null
                ? ""
                : request.roomType().trim().toUpperCase();
        String gameType = request == null || request.gameType() == null
                ? "BACCARAT"
                : request.gameType().trim().toUpperCase();
        int defaultMax = "TIEN_LEN".equals(gameType) ? 4 : 6;
        int maxPlayers = request == null || request.maxPlayers() == null ? defaultMax : request.maxPlayers();

        Room room = roomService.createRoom(
                authentication.getName(),
                roomType,
                maxPlayers,
                gameType);

        return convertToRoomResponse(room);
    }

    // 2. Join Private Room
    @PostMapping("/join/private")
    public RoomResponse joinPrivateRoom(
            @RequestBody JoinPrivateRoomRequest request,
            Authentication authentication) {

        String code = request == null ? "" : request.roomCode();
        Room room = roomService.joinPrivateRoom(
                authentication.getName(),
                code);

        return convertToRoomResponse(room);
    }

    // 3. Join Public Room
    @PostMapping("/join/public/{roomId}")
    public RoomResponse joinPublicRoom(
            @PathVariable Long roomId,
            Authentication authentication) {

        Room room = roomService.joinPublicRoom(
                authentication.getName(),
                roomId);

        return convertToRoomResponse(room);
    }

    // 4. Get Public Rooms
    @GetMapping("/public")
    public List<RoomResponse> getPublicRooms() {
        return roomService.getPublicRooms()
                .stream()
                .map(this::convertToRoomResponse)
                .toList();
    }

    // 4b. Get Active Rooms for Current User
    @GetMapping("/my")
    public List<RoomResponse> getMyRooms(Authentication authentication) {
        return roomService.getMyRooms(authentication.getName())
                .stream()
                .map(this::convertToRoomResponse)
                .toList();
    }

    // Get Room Detail by ID
    @GetMapping("/{roomId}")
    public RoomResponse getRoomById(@PathVariable Long roomId) {

        Room room = roomService.getRoomById(roomId);

        return convertToRoomResponse(room);
    }

    // 5. Get Room Players
    @GetMapping("/{roomId}/players")
    public List<PlayerResponse> getRoomPlayers(
            @PathVariable Long roomId) {

        return roomService.getRoomPlayers(roomId)
                .stream()
                .map(player -> new PlayerResponse(
                        player.getUser().getId(),
                        player.getUser().getUsername(),
                        player.getUser().getDisplayName(),
                        player.isHost(),
                        player.getJoinedAt()))
                .toList();
    }

    // 6. Leave Room
    @PostMapping("/{roomId}/leave")
    public String leaveRoom(
            @PathVariable Long roomId,
            Authentication authentication) {

        roomService.leaveRoom(
                authentication.getName(),
                roomId);

        return "You left the room successfully";
    }

    // 7. Room / Table Live Chat
    @PostMapping("/{roomId}/chat")
    public ChatMessage sendChat(
            @PathVariable Long roomId,
            @RequestBody ChatRequest request,
            Authentication authentication) {
        return roomService.sendChat(
                authentication.getName(),
                roomId,
                request == null ? "" : request.text());
    }

    // Convert Room Entity to Response DTO
    private RoomResponse convertToRoomResponse(Room room) {

        long playerCount = roomPlayerRepository
                .countByRoomIdAndLeftAtIsNull(room.getId());

        return new RoomResponse(
                room.getId(),
                room.getRoomCode(),
                room.getRoomType(),
                room.getGameType() == null ? "BACCARAT" : room.getGameType(),
                room.getStatus(),
                room.getMaxPlayers(),
                playerCount,
                room.getHost().getDisplayName());
    }
}

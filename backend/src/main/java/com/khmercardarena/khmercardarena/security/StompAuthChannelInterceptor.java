package com.khmercardarena.khmercardarena.security;

import java.security.Principal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import com.khmercardarena.khmercardarena.room.RoomPlayerRepository;
import com.khmercardarena.khmercardarena.user.User;
import com.khmercardarena.khmercardarena.user.UserRepository;

/**
 * Secures the STOMP channel: CONNECT needs a valid JWT (Authorization header)
 * and SUBSCRIBE to /topic/room/{id}/... is only allowed for players in that room.
 * Subscriptions to /topic/room/{id}/player/{userId} are additionally restricted to that user.
 */
@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final Pattern ROOM_TOPIC = Pattern.compile("^/topic/room/(\\d+)/(.*)$");
    private static final Pattern PLAYER_SUBTOPIC = Pattern.compile("^player/(\\d+)$");

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final RoomPlayerRepository roomPlayerRepository;

    public StompAuthChannelInterceptor(
            JwtService jwtService,
            UserRepository userRepository,
            RoomPlayerRepository roomPlayerRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.roomPlayerRepository = roomPlayerRepository;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String header = accessor.getFirstNativeHeader("Authorization");
            if (header == null || !header.startsWith("Bearer ") || !jwtService.isTokenValid(header.substring(7))) {
                throw new MessagingException("Unauthorized");
            }
            String username = jwtService.extractUsername(header.substring(7));
            accessor.setUser(new UsernamePasswordAuthenticationToken(username, null, List.of()));
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            Principal principal = accessor.getUser();
            if (principal == null) {
                throw new MessagingException("Unauthorized");
            }
            String destination = accessor.getDestination() == null ? "" : accessor.getDestination();
            Matcher matcher = ROOM_TOPIC.matcher(destination);
            if (!matcher.matches()) {
                throw new MessagingException("Unknown destination");
            }
            Long roomId = Long.valueOf(matcher.group(1));
            User user = userRepository.findByUsername(principal.getName())
                    .orElseThrow(() -> new MessagingException("Unauthorized"));
            if (!roomPlayerRepository.existsByRoomIdAndUserIdAndLeftAtIsNull(roomId, user.getId())) {
                throw new MessagingException("You are not in this room");
            }
            Matcher playerMatcher = PLAYER_SUBTOPIC.matcher(matcher.group(2));
            if (playerMatcher.matches()) {
                Long targetUserId = Long.valueOf(playerMatcher.group(1));
                if (!user.getId().equals(targetUserId)) {
                    throw new MessagingException("Cannot subscribe to another player's private hand");
                }
            }
        }
        return message;
    }
}

package com.khmercardarena.khmercardarena;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * End-to-end test of the whole backend (H2 in-memory DB): register, login, rooms,
 * authenticated STOMP, a live baccarat round with a bot-filled table, settlement and stats.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GameFlowIntegrationTest {

    @Value("${local.server.port}")
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    // ------------------------------------------------------------ helpers

    private HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        builder.method(method, body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body));
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String registerAndLogin(String username) throws Exception {
        HttpResponse<String> register = send("POST", "/api/auth/register", null, """
                {"username":"%s","email":"%s@test.com","password":"password123","displayName":"%s"}
                """.formatted(username, username, username.toUpperCase()));
        assertEquals(201, register.statusCode(), register.body());

        HttpResponse<String> login = send("POST", "/api/auth/login", null, """
                {"identifier":"%s","password":"password123"}
                """.formatted(username));
        assertEquals(200, login.statusCode(), login.body());
        return json.readTree(login.body()).get("token").asString();
    }

    private StompSession connect(String token) throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new JacksonJsonMessageConverter(json));
        StompHeaders headers = new StompHeaders();
        if (token != null) {
            headers.add("Authorization", "Bearer " + token);
        }
        return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers,
                new StompSessionHandlerAdapter() {
                    @Override
                    public void handleException(StompSession session, org.springframework.messaging.simp.stomp.StompCommand command,
                            StompHeaders headers, byte[] payload, Throwable exception) {
                        exception.printStackTrace();
                    }

                    @Override
                    public void handleTransportError(StompSession session, Throwable exception) {
                        exception.printStackTrace();
                    }
                }).get(10, TimeUnit.SECONDS);
    }

    private BlockingQueue<JsonNode> subscribe(StompSession session, String destination) {
        BlockingQueue<JsonNode> queue = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return JsonNode.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                queue.add((JsonNode) payload);
            }
        });
        return queue;
    }

    private JsonNode awaitPhase(BlockingQueue<JsonNode> queue, String phase, int minRound, long timeoutSeconds) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000;
        while (System.currentTimeMillis() < deadline) {
            JsonNode message = queue.poll(500, TimeUnit.MILLISECONDS);
            if (message != null && phase.equals(message.get("phase").asString())
                    && message.get("roundNumber").asInt() >= minRound) {
                return message;
            }
        }
        fail("Timed out waiting for phase " + phase);
        return null;
    }

    // ------------------------------------------------------------ tests

    @Test
    void fullBaccaratFlow() throws Exception {
        assertEquals(200, send("GET", "/api/health", null, null).statusCode());
        assertEquals(200, send("GET", "/api/health?db=true", null, null).statusCode());

        String alice = registerAndLogin("alice");
        String bob = registerAndLogin("bob");
        String carol = registerAndLogin("carol");

        // Auth errors return clean JSON with message
        HttpResponse<String> badLogin = send("POST", "/api/auth/login", null,
                "{\"identifier\":\"alice\",\"password\":\"wrongpass\"}");
        assertEquals(401, badLogin.statusCode());
        assertFalse(json.readTree(badLogin.body()).get("message").asString().isBlank());

        HttpResponse<String> dupRegister = send("POST", "/api/auth/register", null, """
                {"username":"alice","email":"alice2@test.com","password":"password123","displayName":"ALICE"}
                """);
        assertEquals(409, dupRegister.statusCode());
        assertTrue(json.readTree(dupRegister.body()).get("message").asString().contains("Username"));

        HttpResponse<String> shortPassword = send("POST", "/api/auth/register", null, """
                {"username":"newuser","email":"new@test.com","password":"123","displayName":"New"}
                """);
        assertEquals(400, shortPassword.statusCode());
        assertTrue(json.readTree(shortPassword.body()).get("message").asString().contains("password"));

        // New users start with 10,000 chips & can update profile
        JsonNode me = json.readTree(send("GET", "/api/users/me", alice, null).body());
        assertEquals(10000, me.get("chips").asLong());
        assertEquals(0, me.get("roundsPlayed").asLong());

        HttpResponse<String> updatedProfile = send("PUT", "/api/users/me", carol,
                "{\"displayName\":\"Carol Updated\",\"email\":\"carol.new@test.com\"}");
        assertEquals(200, updatedProfile.statusCode());
        assertEquals("Carol Updated", json.readTree(updatedProfile.body()).get("displayName").asString());

        // Alice creates a public room, Bob joins it
        JsonNode room = json.readTree(send("POST", "/api/rooms/create", alice, "{\"roomType\":\"PUBLIC\"}").body());
        long roomId = room.get("roomId").asLong();
        assertEquals("WAITING", room.get("status").asString());

        assertEquals(200, send("POST", "/api/rooms/join/public/" + roomId, bob, null).statusCode());
        assertEquals(2, json.readTree(send("GET", "/api/rooms/" + roomId + "/players", alice, null).body()).size());
        assertEquals(1, json.readTree(send("GET", "/api/rooms/my", bob, null).body()).size());
        // Bad path parameter must return 400 (not 401 via /error)
        assertEquals(400, send("GET", "/api/rooms/not-a-number", bob, null).statusCode());

        // Errors come back as JSON with a message
        HttpResponse<String> badJoin = send("POST", "/api/rooms/join/private", carol, "{\"roomCode\":\"NOPE12\"}");
        assertEquals(404, badJoin.statusCode());
        assertEquals("Room not found", json.readTree(badJoin.body()).get("message").asString());

        // STOMP needs a valid JWT
        try {
            StompSession anonymous = connect(null);
            Thread.sleep(500);
            assertFalse(anonymous.isConnected(), "anonymous connection must not stay connected");
        } catch (Exception expected) {
            // rejected during CONNECT: good
        }

        StompSession aliceSocket = connect(alice);
        BlockingQueue<JsonNode> gameMessages = subscribe(aliceSocket, "/topic/room/" + roomId + "/game");
        BlockingQueue<JsonNode> events = subscribe(aliceSocket, "/topic/room/" + roomId + "/events");
        BlockingQueue<JsonNode> chatMessages = subscribe(aliceSocket, "/topic/room/" + roomId + "/chat");
        Thread.sleep(200);

        // Room chat works for room members and is rejected for outsiders
        assertEquals(200, send("POST", "/api/rooms/" + roomId + "/chat", bob, "{\"text\":\"Let's play!\"}").statusCode());
        assertEquals(403, send("POST", "/api/rooms/" + roomId + "/chat", carol, "{\"text\":\"Hi\"}").statusCode());
        JsonNode chatMsg = chatMessages.poll(5, TimeUnit.SECONDS);
        assertNotNull(chatMsg);
        assertEquals("Let's play!", chatMsg.get("text").asString());
        assertEquals("bob", chatMsg.get("username").asString());

        // Only the host can start; non-members cannot see the table
        assertEquals(403, send("POST", "/api/games/" + roomId + "/start", bob, "{\"fillBots\":true}").statusCode());
        assertEquals(403, send("GET", "/api/games/" + roomId + "/state", carol, null).statusCode());
        assertEquals("NOT_STARTED",
                json.readTree(send("GET", "/api/games/" + roomId + "/state", alice, null).body()).get("phase").asString());

        // Host starts with bots filling the 4 empty seats
        HttpResponse<String> start = send("POST", "/api/games/" + roomId + "/start", alice, "{\"fillBots\":true}");
        assertEquals(200, start.statusCode(), start.body());
        JsonNode started = json.readTree(start.body());
        assertEquals("BETTING", started.get("phase").asString());
        assertEquals(6, started.get("seats").size());
        assertEquals("PLAYING", json.readTree(send("GET", "/api/rooms/" + roomId, alice, null).body()).get("status").asString());
        assertEquals(400, send("POST", "/api/games/" + roomId + "/start", alice, "{\"fillBots\":true}").statusCode());

        // Betting rules are enforced by the server
        HttpResponse<String> tooSmall = send("POST", "/api/games/" + roomId + "/bet", alice,
                "{\"betType\":\"PLAYER\",\"amount\":5}");
        assertEquals(400, tooSmall.statusCode());
        assertTrue(json.readTree(tooSmall.body()).get("message").asString().contains("Minimum"));
        assertEquals(400, send("POST", "/api/games/" + roomId + "/bet", alice,
                "{\"betType\":\"NOPE\",\"amount\":100}").statusCode());
        assertEquals(200, send("POST", "/api/games/" + roomId + "/bet", alice,
                "{\"betType\":\"PLAYER\",\"amount\":100}").statusCode());
        assertEquals(200, send("POST", "/api/games/" + roomId + "/clear-bets", alice, null).statusCode());
        assertEquals(200, send("POST", "/api/games/" + roomId + "/bet", alice,
                "{\"betType\":\"PLAYER\",\"amount\":100}").statusCode());
        assertEquals(400, send("POST", "/api/games/" + roomId + "/bet", alice,
                "{\"betType\":\"BANKER\",\"amount\":100}").statusCode(), "cannot hedge Player and Banker");
        assertEquals(200, send("POST", "/api/games/" + roomId + "/bet", bob,
                "{\"betType\":\"TIE\",\"amount\":50}").statusCode());

        // Live result arrives over the WebSocket
        JsonNode result = awaitPhase(gameMessages, "RESULT", 1, 15);
        assertNotNull(result.get("round"));
        int playerCards = result.get("round").get("playerCards").size();
        assertTrue(playerCards == 2 || playerCards == 3);
        String outcome = result.get("round").get("outcome").asString();
        assertTrue(outcome.equals("PLAYER") || outcome.equals("BANKER") || outcome.equals("TIE"));
        assertEquals(1, result.get("history").size());

        // Alice's chips and stats were settled in the database
        long expectedNet = switch (outcome) {
            case "PLAYER" -> 100;
            case "TIE" -> 0; // Player bet pushes on a tie
            default -> -100;
        };
        JsonNode aliceAfter = json.readTree(send("GET", "/api/users/me", alice, null).body());
        assertEquals(10000 + expectedNet, aliceAfter.get("chips").asLong());
        assertEquals(1, aliceAfter.get("roundsPlayed").asLong());
        assertEquals(expectedNet > 0 ? 1 : 0, aliceAfter.get("roundsWon").asLong());
        assertEquals(expectedNet < 0 ? 1 : 0, aliceAfter.get("roundsLost").asLong());

        long bobNet = "TIE".equals(outcome) ? 400 : -50;
        assertEquals(10000 + bobNet,
                json.readTree(send("GET", "/api/users/me", bob, null).body()).get("chips").asLong());

        // The next round starts automatically
        JsonNode next = awaitPhase(gameMessages, "BETTING", 2, 10);
        assertEquals(2, next.get("roundNumber").asInt());

        // Betting after the deadline is rejected: wait for next RESULT then try
        awaitPhase(gameMessages, "RESULT", 2, 10);
        assertEquals(400, send("POST", "/api/games/" + roomId + "/bet", alice,
                "{\"betType\":\"PLAYER\",\"amount\":100}").statusCode());

        // A player leaving frees the seat; the room stays playing for the rest
        assertEquals(200, send("POST", "/api/rooms/" + roomId + "/leave", bob, null).statusCode());
        JsonNode afterLeave = json.readTree(send("GET", "/api/games/" + roomId + "/state", alice, null).body());
        long humans = 0;
        for (JsonNode seat : afterLeave.get("seats")) {
            if (!seat.get("bot").asBoolean()) {
                humans++;
            }
        }
        assertEquals(1, humans);
        assertEquals(6, afterLeave.get("seats").size(), "a bot takes the free seat");

        // Host ends the game: everybody is told and the room goes back to waiting
        assertEquals(200, send("POST", "/api/games/" + roomId + "/stop", alice, null).statusCode());
        awaitPhase(gameMessages, "ENDED", 1, 10);
        assertEquals("WAITING", json.readTree(send("GET", "/api/rooms/" + roomId, alice, null).body()).get("status").asString());
        assertFalse(events.isEmpty(), "room events were published");

        // When the last player leaves, the room is closed
        assertEquals(200, send("POST", "/api/rooms/" + roomId + "/leave", alice, null).statusCode());
        assertEquals("FINISHED", json.readTree(send("GET", "/api/rooms/" + roomId, alice, null).body()).get("status").asString());

        aliceSocket.disconnect();
    }

    @Test
    void hostIsReassignedWhenHostLeaves() throws Exception {
        String dave = registerAndLogin("dave");
        String erin = registerAndLogin("erin");

        // Host can configure maxPlayers (<= 6) and host reassignment works
        JsonNode room = json.readTree(send("POST", "/api/rooms/create", dave, "{\"roomType\":\"PRIVATE\",\"maxPlayers\":3}").body());
        long roomId = room.get("roomId").asLong();
        assertEquals(3, room.get("maxPlayers").asInt());
        String code = room.get("roomCode").asString();

        // private rooms are not listed publicly
        for (JsonNode listed : json.readTree(send("GET", "/api/rooms/public", erin, null).body())) {
            assertNotEquals(roomId, listed.get("roomId").asLong());
        }

        assertEquals(200, send("POST", "/api/rooms/join/private", erin, "{\"roomCode\":\"" + code + "\"}").statusCode());
        assertEquals(200, send("POST", "/api/rooms/" + roomId + "/leave", dave, null).statusCode());

        JsonNode players = json.readTree(send("GET", "/api/rooms/" + roomId + "/players", erin, null).body());
        assertEquals(1, players.size());
        assertEquals("erin", players.get(0).get("username").asString());
        assertTrue(players.get(0).get("isHost").asBoolean());

        // erin is now host and can start (solo, no bots) and deal early
        assertEquals(200, send("POST", "/api/games/" + roomId + "/start", erin, "{\"fillBots\":false}").statusCode());
        assertEquals(200, send("POST", "/api/games/" + roomId + "/bet", erin, "{\"betType\":\"PLAYER\",\"amount\":50}").statusCode());
        JsonNode dealtEarly = json.readTree(send("POST", "/api/games/" + roomId + "/ready", erin, null).body());
        assertEquals("RESULT", dealtEarly.get("phase").asString());
        assertEquals(200, send("POST", "/api/games/" + roomId + "/stop", erin, null).statusCode());
    }

    @Test
    void dicePokDengAndTienLenEndToEnd() throws Exception {
        String p1 = registerAndLogin("pvphost");
        String p2 = registerAndLogin("pvpfriend");

        // 1. Dice room: create, join, bet SMALL + ODD, ready -> rolls 3 dice & settles
        JsonNode diceRoom = json.readTree(send("POST", "/api/rooms/create", p1,
                "{\"roomType\":\"PUBLIC\",\"maxPlayers\":6,\"gameType\":\"DICE\"}").body());
        long diceId = diceRoom.get("roomId").asLong();
        assertEquals("DICE", diceRoom.get("gameType").asString());
        assertEquals(200, send("POST", "/api/rooms/join/public/" + diceId, p2, null).statusCode());
        assertEquals(200, send("POST", "/api/games/" + diceId + "/start", p1, "{\"fillBots\":true}").statusCode());
        assertEquals(200, send("POST", "/api/games/" + diceId + "/bet", p1, "{\"betType\":\"SMALL\",\"amount\":100}").statusCode());
        assertEquals(200, send("POST", "/api/games/" + diceId + "/bet", p2, "{\"betType\":\"BIG\",\"amount\":100}").statusCode());
        assertEquals(200, send("POST", "/api/games/" + diceId + "/ready", p1, null).statusCode());
        JsonNode diceDone = json.readTree(send("POST", "/api/games/" + diceId + "/ready", p2, null).body());
        assertEquals("RESULT", diceDone.get("phase").asString());
        assertNotNull(diceDone.get("roll"));
        assertTrue(diceDone.get("roll").get("total").asInt() >= 3);
        assertEquals(200, send("POST", "/api/games/" + diceId + "/stop", p1, null).statusCode());

        // 2. Pok Deng PvP room: each friend sees own cards, opponent's cards hidden until showdown
        JsonNode pdRoom = json.readTree(send("POST", "/api/rooms/create", p1,
                "{\"roomType\":\"PRIVATE\",\"maxPlayers\":4,\"gameType\":\"POK_DENG\"}").body());
        long pdId = pdRoom.get("roomId").asLong();
        assertEquals(200, send("POST", "/api/rooms/join/private", p2,
                "{\"roomCode\":\"" + pdRoom.get("roomCode").asString() + "\"}").statusCode());
        assertEquals(200, send("POST", "/api/games/" + pdId + "/start", p1, "{\"fillBots\":false}").statusCode());

        JsonNode p1State = json.readTree(send("GET", "/api/games/" + pdId + "/state", p1, null).body());
        assertEquals("POK_DENG", p1State.get("gameType").asString());
        assertFalse(p1State.get("seats").get(0).get("hand").isNull());

        if ("ACTION".equals(p1State.get("phase").asString())) {
            assertTrue(p1State.get("seats").get(1).get("hand").isNull(), "p2 hand must stay secret");
            send("POST", "/api/games/" + pdId + "/pokdeng/stand", p1, null);
            send("POST", "/api/games/" + pdId + "/pokdeng/stand", p2, null);
        }
        JsonNode pdShowdown = json.readTree(send("GET", "/api/games/" + pdId + "/state", p1, null).body());
        assertEquals("RESULT", pdShowdown.get("phase").asString());
        assertFalse(pdShowdown.get("seats").get(1).get("hand").isNull(), "showdown reveals all hands");
        assertEquals(200, send("POST", "/api/games/" + pdId + "/stop", p1, null).statusCode());

        // 3. Tien Len PvP room: maxPlayers capped at 4, deals 13 cards each, starter can play lowest card
        assertEquals(400, send("POST", "/api/rooms/create", p1,
                "{\"roomType\":\"PRIVATE\",\"maxPlayers\":6,\"gameType\":\"TIEN_LEN\"}").statusCode());
        JsonNode tlRoom = json.readTree(send("POST", "/api/rooms/create", p1,
                "{\"roomType\":\"PRIVATE\",\"maxPlayers\":2,\"gameType\":\"TIEN_LEN\"}").body());
        long tlId = tlRoom.get("roomId").asLong();
        assertEquals(200, send("POST", "/api/rooms/join/private", p2,
                "{\"roomCode\":\"" + tlRoom.get("roomCode").asString() + "\"}").statusCode());
        assertEquals(200, send("POST", "/api/games/" + tlId + "/start", p1, "{\"fillBots\":false}").statusCode());

        JsonNode tlP1 = json.readTree(send("GET", "/api/games/" + tlId + "/state", p1, null).body());
        assertEquals("TIEN_LEN", tlP1.get("gameType").asString());
        assertEquals(13, tlP1.get("seats").get(0).get("hand").size());
        assertTrue(tlP1.get("seats").get(1).get("hand").isNull());
        int turn = tlP1.get("currentTurnIndex").asInt();
        String starterToken = (turn == 0) ? p1 : p2;
        JsonNode starterState = json.readTree(send("GET", "/api/games/" + tlId + "/state", starterToken, null).body());
        JsonNode firstCard = starterState.get("seats").get(turn).get("hand").get(0);
        String playBody = "{\"cards\":[{\"rank\":\"" + firstCard.get("rank").asString()
                + "\",\"suit\":\"" + firstCard.get("suit").asString() + "\"}]}";
        HttpResponse<String> played = send("POST", "/api/games/" + tlId + "/tienlen/play", starterToken, playBody);
        assertEquals(200, played.statusCode(), played.body());
        JsonNode afterPlay = json.readTree(played.body());
        assertEquals(1, afterPlay.get("tableCards").size());
        assertEquals(12, afterPlay.get("seats").get(turn).get("cardCount").asInt());
        assertEquals(200, send("POST", "/api/games/" + tlId + "/stop", p1, null).statusCode());
    }
}

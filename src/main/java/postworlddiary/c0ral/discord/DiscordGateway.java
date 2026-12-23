package postworlddiary.c0ral.discord;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Minimal Discord gateway client (v10) using Java's built-in WebSocket support.
 * Handles Hello/heartbeat, Identify, Resume, reconnects and INTERACTION_CREATE dispatches.
 */
final class DiscordGateway {

    interface Handler {
        void onReady(String applicationId, boolean resumed);

        void onInteraction(JsonObject interaction);

        void onMessageCreate(JsonObject message);

        void onDisconnected(int code, String reason);
    }

    private static final Gson GSON = new Gson();
    private static final String DEFAULT_GATEWAY = "wss://gateway.discord.gg";
    private static final int INTENTS_BASE = (1 << 0) | (1 << 9); // GUILDS | GUILD_MESSAGES
    private static final int INTENT_MESSAGE_CONTENT = 1 << 15;

    private final String token;
    private final boolean readMessages;
    private final Consumer<String> infoLog;
    private final Consumer<String> warnLog;
    private final Handler handler;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final ScheduledExecutorService heartbeatExecutor =
            Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "c0ral-discord-heartbeat"));
    private final ScheduledExecutorService sender =
            Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "c0ral-discord-send"));

    private final AtomicBoolean running = new AtomicBoolean(false);

    private volatile Thread loopThread;
    private volatile Connection connection;
    private volatile WebSocket socket;
    private volatile String sessionId;
    private volatile String resumeUrl;
    private volatile String applicationId;
    private volatile long lastSequence = -1L;
    private volatile int heartbeatIntervalMs = 41_250;
    private volatile boolean awaitingHeartbeatAck;
    private volatile long lastHeartbeatSent;
    private volatile ScheduledFuture<?> heartbeatFuture;
    private volatile int lastCloseCode;
    private volatile String lastCloseReason = "";
    private volatile boolean sawReady;

    DiscordGateway(String token, boolean readMessages, Consumer<String> infoLog,
                   Consumer<String> warnLog, Handler handler) {
        this.token = token;
        this.readMessages = readMessages;
        this.infoLog = infoLog;
        this.warnLog = warnLog;
        this.handler = handler;
    }

    void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        loopThread = Thread.ofVirtual().name("c0ral-discord-gateway").start(this::runLoop);
    }

    void stop() {
        running.set(false);
        Connection current = connection;
        if (current != null) {
            current.terminate(1000, "shutdown");
        }
        WebSocket ws = socket;
        if (ws != null) {
            try {
                ws.abort();
            } catch (RuntimeException ignored) {
                // Already closed.
            }
        }
        Thread thread = loopThread;
        if (thread != null) {
            thread.interrupt();
        }
        sender.shutdownNow();
        heartbeatExecutor.shutdownNow();
    }

    private static Thread daemon(Runnable runnable, String name) {
        Thread thread = new Thread(runnable, name);
        thread.setDaemon(true);
        return thread;
    }

    private void runLoop() {
        long backoffMs = 1_000L;
        try {
            while (running.get()) {
                sawReady = false;
                try {
                    connectAndWait();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception ex) {
                    if (running.get()) {
                        warnLog.accept("Discord gateway connection failed: " + ex.getMessage());
                    }
                }

                if (!running.get()) {
                    break;
                }

                int code = lastCloseCode;
                if (code == 4004) {
                    warnLog.accept("Discord rejected the bot token (close code 4004). "
                            + "Check discord.token in config.yml or run /discord configure.");
                    running.set(false);
                    break;
                }
                if (code == 4010 || code == 4011 || code == 4012 || code == 4013 || code == 4014) {
                    if (code == 4014 && readMessages) {
                        warnLog.accept("Discord rejected the requested gateway intents (4014). Enable "
                                + "Message Content Intent for the bot in the Discord Developer Portal, "
                                + "or turn off Show Discord messages in Minecraft in /discord configure.");
                    } else {
                        warnLog.accept("Discord gateway closed with code " + code
                                + ". Check the bot token and gateway intents.");
                    }
                    running.set(false);
                    break;
                }
                if (code == 4007 || code == 4009) {
                    sessionId = null;
                    resumeUrl = null;
                    lastSequence = -1L;
                }

                long waitMs = sawReady ? 1_500L : backoffMs;
                if (!sawReady) {
                    backoffMs = Math.min(60_000L, backoffMs * 2);
                } else {
                    backoffMs = 1_000L;
                }
                try {
                    Thread.sleep(waitMs);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        } finally {
            stopHeartbeat();
            sender.shutdownNow();
            heartbeatExecutor.shutdownNow();
        }
    }

    private void connectAndWait() throws Exception {
        lastCloseCode = 0;
        lastCloseReason = "";
        Connection conn = new Connection();
        connection = conn;
        WebSocket ws = http.newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .buildAsync(URI.create(gatewayUrl()), conn)
                .get(20, TimeUnit.SECONDS);
        conn.ws = ws;
        socket = ws;
        try {
            conn.latch.await();
        } finally {
            stopHeartbeat();
            conn.terminate(1000, "closed");
            if (socket == ws) {
                socket = null;
            }
            if (connection == conn) {
                connection = null;
            }
        }
    }

    private String gatewayUrl() {
        String base = DEFAULT_GATEWAY;
        String resume = resumeUrl;
        if (sessionId != null && resume != null && !resume.isBlank()) {
            base = resume;
        }
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/?v=10&encoding=json";
    }

    private void handleHello(JsonObject data) {
        long interval = data.has("heartbeat_interval") ? data.get("heartbeat_interval").getAsLong() : 41_250L;
        heartbeatIntervalMs = (int) Math.max(1_000L, interval);
        awaitingHeartbeatAck = false;
        stopHeartbeat();
        heartbeatFuture = heartbeatExecutor.scheduleAtFixedRate(
                this::heartbeatTick, heartbeatIntervalMs, heartbeatIntervalMs, TimeUnit.MILLISECONDS);

        if (sessionId != null) {
            sendResume();
        } else {
            sendIdentify();
        }
    }

    private void sendIdentify() {
        JsonObject properties = new JsonObject();
        properties.addProperty("os", "linux");
        properties.addProperty("browser", "c0ral");
        properties.addProperty("device", "c0ral");

        JsonObject data = new JsonObject();
        data.addProperty("token", token);
        data.addProperty("intents", readMessages ? INTENTS_BASE | INTENT_MESSAGE_CONTENT : INTENTS_BASE);
        data.add("properties", properties);
        sendOp(2, data);
    }

    private void sendResume() {
        JsonObject data = new JsonObject();
        data.addProperty("token", token);
        data.addProperty("session_id", sessionId);
        if (lastSequence >= 0) {
            data.addProperty("seq", lastSequence);
        } else {
            data.add("seq", JsonNull.INSTANCE);
        }
        sendOp(6, data);
    }

    private void heartbeatTick() {
        if (!running.get()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (awaitingHeartbeatAck && now - lastHeartbeatSent > heartbeatIntervalMs + 5_000L) {
            failConnection(0, "heartbeat ACK timeout");
            return;
        }
        awaitingHeartbeatAck = true;
        lastHeartbeatSent = now;
        sendHeartbeat();
    }

    private void sendHeartbeat() {
        JsonObject root = new JsonObject();
        root.addProperty("op", 1);
        if (lastSequence >= 0) {
            root.addProperty("d", lastSequence);
        } else {
            root.add("d", JsonNull.INSTANCE);
        }
        sendJson(GSON.toJson(root));
    }

    private void sendOp(int op, JsonElement data) {
        JsonObject root = new JsonObject();
        root.addProperty("op", op);
        root.add("d", data);
        sendJson(GSON.toJson(root));
    }

    private void sendJson(String json) {
        if (sender.isShutdown()) {
            return;
        }
        try {
            sender.execute(() -> {
                WebSocket ws = socket;
                if (ws == null) {
                    return;
                }
                try {
                    ws.sendText(json, true).get(10, TimeUnit.SECONDS);
                } catch (Exception ex) {
                    failConnection(0, "send failed: " + ex.getMessage());
                }
            });
        } catch (RuntimeException ignored) {
            // Sender was shut down while reconnecting.
        }
    }

    private void stopHeartbeat() {
        ScheduledFuture<?> future = heartbeatFuture;
        if (future != null) {
            future.cancel(false);
            heartbeatFuture = null;
        }
    }

    private void failConnection(int code, String reason) {
        Connection conn = connection;
        if (conn != null) {
            conn.terminate(code, reason);
        }
    }

    private final class Connection implements WebSocket.Listener {
        private final CountDownLatch latch = new CountDownLatch(1);
        private final AtomicBoolean done = new AtomicBoolean(false);
        private final StringBuilder partial = new StringBuilder();
        private volatile WebSocket ws;

        @Override
        public void onOpen(WebSocket webSocket) {
            this.ws = webSocket;
            socket = webSocket;
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                String text = partial.toString();
                partial.setLength(0);
                try {
                    handlePayload(text);
                } catch (Exception ex) {
                    warnLog.accept("Discord gateway payload error: " + ex.getMessage());
                }
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, java.nio.ByteBuffer data, boolean last) {
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            terminate(statusCode, reason == null ? "" : reason);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            terminate(0, error == null ? "websocket error" : error.getMessage());
        }

        private void terminate(int code, String reason) {
            if (!done.compareAndSet(false, true)) {
                return;
            }
            lastCloseCode = code;
            lastCloseReason = reason == null ? "" : reason;
            handler.onDisconnected(code, lastCloseReason);
            latch.countDown();
            WebSocket current = ws;
            if (current != null) {
                try {
                    current.abort();
                } catch (RuntimeException ignored) {
                    // Already closed.
                }
            }
        }

        private void handlePayload(String text) {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) {
                return;
            }
            JsonObject payload = parsed.getAsJsonObject();
            if (!payload.has("op")) {
                return;
            }
            int op = payload.get("op").getAsInt();
            if (payload.has("s") && payload.get("s").isJsonPrimitive()) {
                lastSequence = payload.get("s").getAsLong();
            }

            switch (op) {
                case 0 -> handleDispatch(payload);
                case 1 -> sendHeartbeat();
                case 7 -> failConnection(4000, "reconnect requested");
                case 9 -> {
                    sessionId = null;
                    resumeUrl = null;
                    lastSequence = -1L;
                    failConnection(4000, "invalid session");
                }
                case 10 -> {
                    if (payload.get("d").isJsonObject()) {
                        handleHello(payload.getAsJsonObject("d"));
                    }
                }
                case 11 -> awaitingHeartbeatAck = false;
                default -> {
                    // Unknown opcodes are ignored.
                }
            }
        }

        private void handleDispatch(JsonObject payload) {
            String type = payload.has("t") && payload.get("t").isJsonPrimitive()
                    ? payload.get("t").getAsString() : "";
            JsonObject data = payload.has("d") && payload.get("d").isJsonObject()
                    ? payload.getAsJsonObject("d") : null;
            if (data == null) {
                return;
            }

            switch (type) {
                case "READY" -> {
                    sawReady = true;
                    String sid = stringOrNull(data, "session_id");
                    if (sid != null) {
                        sessionId = sid;
                    }
                    String resume = stringOrNull(data, "resume_gateway_url");
                    if (resume != null) {
                        resumeUrl = resume;
                    }
                    String appId = null;
                    if (data.has("application") && data.get("application").isJsonObject()) {
                        appId = stringOrNull(data.getAsJsonObject("application"), "id");
                    }
                    if (appId != null) {
                        applicationId = appId;
                    }
                    infoLog.accept("Discord bot connected.");
                    handler.onReady(applicationId, false);
                }
                case "RESUMED" -> {
                    sawReady = true;
                    infoLog.accept("Discord bot reconnected and resumed its session.");
                    handler.onReady(applicationId, true);
                }
                case "INTERACTION_CREATE" -> handler.onInteraction(data);
                case "MESSAGE_CREATE" -> handler.onMessageCreate(data);
                default -> {
                    // Other dispatches are not used.
                }
            }
        }
    }

    private static String stringOrNull(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        return element.getAsString();
    }
}

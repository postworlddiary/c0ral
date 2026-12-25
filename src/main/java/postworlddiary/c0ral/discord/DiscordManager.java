package postworlddiary.c0ral.discord;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.chat.ChatListener;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.storage.DebouncedFileSaver;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Discord bot integration: mirrors chat, posts join/leave and server notices, keeps one live
 * status message edited in place, answers /list and /recent slash commands, and lets players
 * hide their messages with /discord disable.
 */
public final class DiscordManager implements Listener {

    private static final int BRAND_COLOR = 0xFF8559;
    private static final int JOIN_COLOR = 0x57F287;
    private static final int LEAVE_COLOR = 0x95A5A6;
    private static final Pattern WEBHOOK_PATH = Pattern.compile(
            "^/api/(?:v\\d+/)?webhooks/(\\d+)/([^/]+)/?$");
    private static final Pattern MENTION_USER = Pattern.compile("<@!?(\\d+)>");
    private static final Pattern MENTION_CHANNEL = Pattern.compile("<#(\\d+)>");
    private static final Pattern CUSTOM_EMOJI = Pattern.compile("<a?:([A-Za-z0-9_]+):\\d+>");

    private final C0ralPlugin plugin;
    private final NicknameManager nicknames;
    private final Gson gson = new GsonBuilder().create();
    private final String userAgent;
    private final Path hiddenFile;
    private final Path stateFile;
    private final DebouncedFileSaver hiddenSaver;
    private final DebouncedFileSaver stateSaver;
    private final Set<UUID> hiddenPlayers = ConcurrentHashMap.newKeySet();
    private final Deque<RecentEntry> recent = new ArrayDeque<>();
    private final Object recentLock = new Object();
    private final Object statusLock = new Object();
    private final AtomicBoolean statusUpdateScheduled = new AtomicBoolean(false);
    private final AtomicLong gatewayGeneration = new AtomicLong();

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService statusScheduler =
            Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "c0ral-discord-status");
                thread.setDaemon(true);
                return thread;
            });

    private volatile boolean enabled;
    private volatile String token = "";
    private volatile String webhookUrl = "";
    private volatile String channelId = "";
    private volatile boolean onlyJoinLeave;
    private volatile boolean forwardChat;
    private volatile boolean discordToMinecraft;
    private volatile boolean joinLeave;
    private volatile boolean serverStatus;
    private volatile boolean statusMessageEnabled;
    private volatile int statusIntervalSeconds = 30;
    private volatile int recentLimit = 25;

    private volatile String channelName;
    private volatile String guildName;
    private volatile String guildId;
    private volatile String applicationId;
    private volatile String statusMessageId;
    private volatile String statusChannelId;
    private volatile DiscordGateway gateway;
    private volatile boolean gatewayReady;
    private volatile boolean startupPosted;
    private volatile boolean shuttingDown;
    private volatile boolean silenced;
    private volatile BukkitTask statusTask;
    private volatile long lastApiWarningAt;
    private volatile String lastApiWarning = "";

    public DiscordManager(C0ralPlugin plugin, NicknameManager nicknames) {
        this.plugin = plugin;
        this.nicknames = nicknames;
        this.userAgent = "c0ral/" + plugin.getPluginMeta().getVersion();
        this.hiddenFile = plugin.getDataFolder().toPath().resolve("discord-hidden.yml");
        this.stateFile = plugin.getDataFolder().toPath().resolve("discord-state.yml");
        this.hiddenSaver = new DebouncedFileSaver(
                plugin, hiddenFile, "discord-hidden.yml", this::serializeHidden);
        this.stateSaver = new DebouncedFileSaver(
                plugin, stateFile, "discord-state.yml", this::serializeState);
    }

    public void start() {
        loadHidden();
        loadState();
        refreshConfig();
        scheduleStatusTask();
        if (isActive()) {
            if (usesWebhook()) {
                plugin.getLogger().info("Discord webhook integration enabled (posting only; "
                        + "slash commands /list and /recent require a bot token).");
                postStartupIfNeeded();
                requestStatusUpdate();
            } else {
                plugin.getLogger().info("Connecting Discord integration...");
                startGateway();
            }
        }
    }

    public void reload() {
        refreshConfig();
        stopGateway();
        gatewayReady = false;
        channelName = null;
        guildName = null;
        guildId = null;
        applicationId = null;
        scheduleStatusTask();
        if (isActive()) {
            if (usesWebhook()) {
                plugin.getLogger().info("Discord webhook integration enabled (posting only; "
                        + "slash commands /list and /recent require a bot token).");
                postStartupIfNeeded();
                requestStatusUpdate();
            } else {
                plugin.getLogger().info("Reloading Discord integration...");
                startGateway();
            }
        } else {
            plugin.getLogger().info("Discord integration is disabled.");
        }
    }

    public void shutdown() {
        shuttingDown = true;
        BukkitTask task = statusTask;
        if (task != null) {
            task.cancel();
            statusTask = null;
        }
        boolean announceStop = serverStatusActive() && postReady();
        stopGateway();
        if (announceStop) {
            postEmbed(serverEmbed("Server shutting down", "The server is now offline."), 3, 1);
        }
        statusScheduler.shutdownNow();
        executor.shutdownNow();
        stateSaver.flushSync();
        hiddenSaver.flushSync();
    }

    public boolean isActive() {
        return !silenced && isConfigured();
    }

    private boolean isConfigured() {
        return enabled && (usesWebhook() || (!token.isBlank() && !channelId.isBlank()));
    }

    public boolean isSilenced() {
        return silenced;
    }

    /**
     * Toggles the Discord silence switch. Silencing posts a disconnect notice and stops the
     * gateway, bot commands, chat mirroring, and status updates. Running it again posts a
     * reconnect notice and starts the integration back up.
     *
     * @return true when the integration is now silenced, false when it was re-enabled
     */
    public boolean toggleSilence() {
        boolean nowSilenced = !silenced;
        if (nowSilenced) {
            if (isConfigured()) {
                runAsync(() -> postEmbed(serverEmbed("Discord bot silenced",
                        "Bot temporarily disconnected by admin."), 15, 3));
            }
            silenced = true;
            stopGateway();
        } else {
            silenced = false;
            if (isConfigured()) {
                runAsync(() -> postEmbed(serverEmbed("Discord bot re-enabled",
                        "Bot re-enabled by admin."), 15, 3));
                if (usesWebhook()) {
                    requestStatusUpdate();
                } else {
                    startGateway();
                }
            }
        }
        return nowSilenced;
    }

    public boolean isGatewayReady() {
        return gatewayReady;
    }

    public boolean isWebhookMode() {
        return usesWebhook();
    }

    private boolean usesWebhook() {
        return !webhookUrl.isBlank() && (token.isBlank() || channelId.isBlank());
    }

    private boolean postReady() {
        return usesWebhook() || gatewayReady;
    }

    public boolean isHidden(UUID uuid) {
        return hiddenPlayers.contains(uuid);
    }

    public void setHidden(UUID uuid, boolean hidden) {
        if (hidden) {
            hiddenPlayers.add(uuid);
        } else {
            hiddenPlayers.remove(uuid);
        }
        hiddenSaver.markDirty();
    }

    public String channelDisplay() {
        String name = channelName;
        return name != null && !name.isBlank() ? "#" + name : "the configured Discord channel";
    }

    public String guildDisplay() {
        String name = guildName;
        return name != null && !name.isBlank() ? name : "the Discord server";
    }

    public boolean isChatMirroringActive() {
        return chatActive();
    }

    /**
     * Called from the async chat event. Captures the sender data and posts the embed off the
     * main thread.
     */
    public void onChat(Player player, Component message) {
        if (!chatActive() || shuttingDown) {
            return;
        }
        UUID uuid = player.getUniqueId();
        String display = nicknames.getPlainDisplayName(player);
        boolean hidden = hiddenPlayers.contains(uuid);
        String text = message == null ? "" : PlainTextComponentSerializer.plainText().serialize(message);
        runAsync(() -> postEmbed(chatEmbed(uuid, display, hidden, text), 15, 3));
    }

    private void refreshConfig() {
        FileConfiguration config = plugin.getConfig();
        enabled = config.getBoolean("discord.enabled", false);
        String configuredToken = config.getString("discord.token", "");
        configuredToken = configuredToken == null ? "" : configuredToken.trim();
        String configuredWebhook = config.getString("discord.webhook-url", "");
        configuredWebhook = configuredWebhook == null ? "" : configuredWebhook.trim();
        if (isWebhookUrl(configuredToken)) {
            configuredWebhook = configuredToken;
            configuredToken = "";
        }
        String normalizedWebhook = normalizeWebhookUrl(configuredWebhook);
        if (!configuredWebhook.isBlank() && normalizedWebhook == null) {
            plugin.getLogger().warning("discord.webhook-url is not a valid Discord webhook URL.");
        }
        webhookUrl = normalizedWebhook == null ? "" : normalizedWebhook;
        token = configuredToken;
        String configuredChannel = config.getString("discord.channel-id", "");
        channelId = configuredChannel == null ? "" : configuredChannel.trim();
        onlyJoinLeave = config.getBoolean("discord.only-join-leave", false);
        forwardChat = config.getBoolean("discord.chat.enabled", false);
        discordToMinecraft = config.getBoolean("discord.chat.from-discord", false);
        joinLeave = config.getBoolean("discord.join-leave.enabled", true);
        serverStatus = config.getBoolean("discord.server-status", true);
        statusMessageEnabled = config.getBoolean("discord.status-message.enabled", false);
        statusIntervalSeconds = Math.max(10, Math.min(3600,
                config.getInt("discord.status-message.interval-seconds", 30)));
        recentLimit = Math.max(1, Math.min(100, config.getInt("discord.recent-limit", 25)));
        synchronized (recentLock) {
            while (recent.size() > recentLimit) {
                recent.removeFirst();
            }
        }
    }

    private boolean chatActive() {
        return isActive() && forwardChat && !onlyJoinLeave;
    }

    private boolean discordToMinecraftActive() {
        return isActive() && forwardChat && discordToMinecraft && !onlyJoinLeave && !usesWebhook();
    }

    private boolean joinLeaveActive() {
        return isActive() && (joinLeave || onlyJoinLeave);
    }

    private boolean serverStatusActive() {
        return isActive() && serverStatus && !onlyJoinLeave;
    }

    private boolean statusActive() {
        return isActive() && statusMessageEnabled && !onlyJoinLeave;
    }

    private void postStartupIfNeeded() {
        if (serverStatusActive() && !startupPosted) {
            startupPosted = true;
            runAsync(() -> postEmbed(serverEmbed("Server started", "The server is now online."), 15, 3));
        }
    }

    private void startGateway() {
        String currentToken = token;
        if (!isActive() || currentToken.isBlank()) {
            return;
        }
        long generation = gatewayGeneration.incrementAndGet();
        DiscordGateway.Handler handler = new DiscordGateway.Handler() {
            @Override
            public void onReady(String appId, boolean resumed) {
                if (generation != gatewayGeneration.get() || shuttingDown) {
                    return;
                }
                handleReady(appId, resumed, generation);
            }

            @Override
            public void onInteraction(JsonObject interaction) {
                if (generation != gatewayGeneration.get() || shuttingDown) {
                    return;
                }
                handleInteraction(interaction);
            }

            @Override
            public void onMessageCreate(JsonObject message) {
                if (generation != gatewayGeneration.get() || shuttingDown) {
                    return;
                }
                runAsync(() -> handleDiscordMessage(message));
            }

            @Override
            public void onDisconnected(int code, String reason) {
                if (generation != gatewayGeneration.get()) {
                    return;
                }
                gatewayReady = false;
            }
        };
        DiscordGateway newGateway = new DiscordGateway(
                currentToken,
                discordToMinecraftActive(),
                message -> plugin.getLogger().info(message),
                message -> plugin.getLogger().warning(message),
                handler);
        gateway = newGateway;
        newGateway.start();
    }

    private void stopGateway() {
        gatewayGeneration.incrementAndGet();
        DiscordGateway current = gateway;
        gateway = null;
        gatewayReady = false;
        if (current != null) {
            current.stop();
        }
    }

    private void handleReady(String appId, boolean resumed, long generation) {
        gatewayReady = true;
        if (resumed) {
            requestStatusUpdate();
            return;
        }

        requestStatusUpdate();
        runAsync(() -> {
            if (generation != gatewayGeneration.get() || shuttingDown) {
                return;
            }
            fetchChannelInfo();
            if (generation != gatewayGeneration.get() || shuttingDown) {
                return;
            }
            String resolvedAppId = appId != null && !appId.isBlank() ? appId : resolveApplicationId();
            if (resolvedAppId != null) {
                applicationId = resolvedAppId;
                registerSlashCommands(resolvedAppId);
            }
            if (generation != gatewayGeneration.get() || shuttingDown) {
                return;
            }
            if (serverStatusActive() && !startupPosted) {
                startupPosted = true;
                postEmbed(serverEmbed("Server started", "The server is now online."), 15, 3);
            }
        });
    }

    private void fetchChannelInfo() {
        if (usesWebhook()) {
            return;
        }
        String channel = channelId;
        if (channel.isBlank()) {
            return;
        }
        ApiResult response = api("GET", "/channels/" + channel, null, true, 10, 1);
        if (!response.ok()) {
            channelName = null;
            guildId = null;
            guildName = null;
            logApiFailure("read channel " + channel, response);
            return;
        }
        JsonObject channelObject = parseObject(response.body());
        if (channelObject == null) {
            return;
        }
        channelName = stringOrNull(channelObject, "name");
        String resolvedGuild = stringOrNull(channelObject, "guild_id");
        guildId = resolvedGuild;
        if (resolvedGuild == null || resolvedGuild.isBlank()) {
            guildName = null;
            return;
        }
        ApiResult guildResponse = api("GET", "/guilds/" + resolvedGuild, null, true, 10, 1);
        if (guildResponse.ok()) {
            JsonObject guildObject = parseObject(guildResponse.body());
            if (guildObject != null) {
                guildName = stringOrNull(guildObject, "name");
            }
        }
    }

    private String resolveApplicationId() {
        ApiResult response = api("GET", "/applications/@me", null, true, 10, 1);
        if (response.ok()) {
            JsonObject object = parseObject(response.body());
            if (object != null) {
                String id = stringOrNull(object, "id");
                if (id != null && !id.isBlank()) {
                    return id;
                }
            }
        }
        ApiResult userResponse = api("GET", "/users/@me", null, true, 10, 1);
        if (userResponse.ok()) {
            JsonObject object = parseObject(userResponse.body());
            if (object != null) {
                String id = stringOrNull(object, "id");
                if (id != null && !id.isBlank()) {
                    return id;
                }
            }
        }
        return null;
    }

    private void registerSlashCommands(String appId) {
        JsonArray commands = new JsonArray();

        JsonObject listCommand = new JsonObject();
        listCommand.addProperty("name", "list");
        listCommand.addProperty("description", "Show all players currently online on the server.");
        listCommand.addProperty("type", 1);
        commands.add(listCommand);

        JsonObject recentCommand = new JsonObject();
        recentCommand.addProperty("name", "recent");
        recentCommand.addProperty("description", "Show the last 3 players who joined or left the server.");
        recentCommand.addProperty("type", 1);
        commands.add(recentCommand);

        String resolvedGuild = guildId;
        if (resolvedGuild != null && !resolvedGuild.isBlank()) {
            ApiResult guildResponse = api("PUT",
                    "/applications/" + appId + "/guilds/" + resolvedGuild + "/commands",
                    commands, true, 15, 1);
            if (guildResponse.ok()) {
                plugin.getLogger().info("Registered Discord slash commands /list and /recent.");
                return;
            }
        }

        ApiResult globalResponse = api("PUT", "/applications/" + appId + "/commands",
                commands, true, 15, 1);
        if (globalResponse.ok()) {
            plugin.getLogger().info("Registered Discord slash commands /list and /recent.");
        } else {
            logApiFailure("register Discord slash commands", globalResponse);
        }
    }

    private void handleInteraction(JsonObject interaction) {
        String interactionId = stringOrNull(interaction, "id");
        String interactionToken = stringOrNull(interaction, "token");
        if (interactionId == null || interactionToken == null) {
            return;
        }
        JsonObject data = interaction.has("data") && interaction.get("data").isJsonObject()
                ? interaction.getAsJsonObject("data") : null;
        if (data == null) {
            return;
        }
        String command = stringOrNull(data, "name");
        if (command == null) {
            return;
        }

        if (command.equalsIgnoreCase("list")) {
            runAsync(() -> {
                try {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (shuttingDown) {
                            return;
                        }
                        List<String> names = onlineNames();
                        runAsync(() -> respondInteraction(
                                interactionId, interactionToken, listEmbed(names)));
                    });
                } catch (RuntimeException ignored) {
                    // Plugin is disabling.
                }
            });
        } else if (command.equalsIgnoreCase("recent")) {
            List<RecentEntry> entries = recentSnapshot(3);
            runAsync(() -> respondInteraction(
                    interactionId, interactionToken, recentEmbed(entries)));
        } else {
            JsonObject embed = simpleEmbed("Unknown command",
                    "c0ral only supports /list and /recent.", BRAND_COLOR);
            runAsync(() -> respondInteraction(interactionId, interactionToken, embed));
        }
    }

    private void respondInteraction(String interactionId, String interactionToken, JsonObject embed) {
        JsonObject body = new JsonObject();
        body.addProperty("type", 4);
        JsonObject data = new JsonObject();
        data.add("embeds", embeds(embed));
        data.add("allowed_mentions", allowedMentions());
        body.add("data", data);
        ApiResult response = api("POST",
                "/interactions/" + interactionId + "/" + interactionToken + "/callback",
                body, false, 10, 1);
        if (!response.ok()) {
            logApiFailure("respond to a Discord slash command", response);
        }
    }

    private void handleDiscordMessage(JsonObject message) {
        if (!discordToMinecraftActive() || shuttingDown) {
            return;
        }
        String channel = channelId;
        if (channel.isBlank() || !channel.equals(stringOrNull(message, "channel_id"))) {
            return;
        }
        if (message.has("webhook_id") && !message.get("webhook_id").isJsonNull()) {
            return;
        }
        if (!message.has("author") || !message.get("author").isJsonObject()) {
            return;
        }
        JsonObject author = message.getAsJsonObject("author");
        if (author.has("bot") && author.get("bot").isJsonPrimitive()
                && author.get("bot").getAsBoolean()) {
            return;
        }
        String username = stringOrNull(author, "username");
        if (username == null || username.isBlank()) {
            username = "Discord user";
        }
        String content = stringOrNull(message, "content");
        if (content == null) {
            return;
        }
        content = resolveDiscordContent(content.strip(), message)
                .replace('\n', ' ')
                .replace('\r', ' ')
                .strip();
        if (content.isEmpty()) {
            return;
        }
        content = truncate(content, 1000);

        Component line = Component.text("[Discord]", NamedTextColor.GRAY)
                .append(Component.text(" <" + username + "> ", NamedTextColor.GRAY))
                .append(ChatListener.linkify(Component.text(content, NamedTextColor.WHITE)));
        try {
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (Player online : Bukkit.getOnlinePlayers()) {
                    online.sendMessage(line);
                }
                Bukkit.getConsoleSender().sendMessage(line);
            });
        } catch (RuntimeException ignored) {
            // Plugin is disabling.
        }
    }

    private static String resolveDiscordContent(String content, JsonObject message) {
        Map<String, String> mentionedUsers = new HashMap<>();
        if (message.has("mentions") && message.get("mentions").isJsonArray()) {
            for (JsonElement element : message.getAsJsonArray("mentions")) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject mention = element.getAsJsonObject();
                String id = stringOrNull(mention, "id");
                String username = stringOrNull(mention, "username");
                if (id != null && username != null) {
                    mentionedUsers.put(id, username);
                }
            }
        }
        String resolved = replaceMatches(content, MENTION_USER, match -> {
            String username = mentionedUsers.get(match.group(1));
            return "@" + (username != null ? username : "user");
        });
        resolved = replaceMatches(resolved, MENTION_CHANNEL, match -> "#channel");
        return CUSTOM_EMOJI.matcher(resolved).replaceAll(":$1:");
    }

    private static String replaceMatches(String input, Pattern pattern,
                                         java.util.function.Function<Matcher, String> replacer) {
        Matcher matcher = pattern.matcher(input);
        StringBuilder out = new StringBuilder(input.length());
        int last = 0;
        while (matcher.find()) {
            out.append(input, last, matcher.start());
            out.append(replacer.apply(matcher));
            last = matcher.end();
        }
        out.append(input, last, input.length());
        return out.toString();
    }

    private void scheduleStatusTask() {
        BukkitTask existing = statusTask;
        if (existing != null) {
            existing.cancel();
            statusTask = null;
        }
        if (!statusActive() || shuttingDown) {
            return;
        }
        long ticks = Math.max(10, statusIntervalSeconds) * 20L;
        try {
            statusTask = Bukkit.getScheduler().runTaskTimer(
                    plugin, this::requestStatusUpdate, ticks, ticks);
        } catch (RuntimeException ignored) {
            // Plugin is disabling.
        }
    }

    private void requestStatusUpdate() {
        if (!statusActive() || !postReady() || shuttingDown) {
            return;
        }
        if (!statusUpdateScheduled.compareAndSet(false, true)) {
            return;
        }
        try {
            statusScheduler.schedule(() -> {
                statusUpdateScheduled.set(false);
                if (!statusActive() || !postReady() || shuttingDown) {
                    return;
                }
                try {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!statusActive() || !postReady() || shuttingDown) {
                            return;
                        }
                        List<String> names = onlineNames();
                        try {
                            statusScheduler.execute(() -> pushStatusMessage(names));
                        } catch (RejectedExecutionException ignored) {
                            // Plugin is disabling.
                        }
                    });
                } catch (RuntimeException ignored) {
                    // Plugin is disabling.
                }
            }, 1_500, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ex) {
            statusUpdateScheduled.set(false);
        }
    }

    private void pushStatusMessage(List<String> names) {
        if (!statusActive() || shuttingDown) {
            return;
        }
        boolean webhook = usesWebhook();
        String channel = channelId;
        if (!webhook && channel.isBlank()) {
            return;
        }
        String targetKey = webhook ? "webhook" : channel;
        JsonObject embed = statusEmbed(names);
        String existingId;
        String existingChannel;
        synchronized (statusLock) {
            existingId = statusMessageId;
            existingChannel = statusChannelId;
        }

        if (existingId != null && !existingId.isBlank()
                && existingChannel != null && targetKey.equals(existingChannel)) {
            ApiResult edit = editEmbed(channel, existingId, embed);
            if (edit.ok()) {
                return;
            }
            if (edit.status() != 404 && edit.status() != 400) {
                logApiFailure("edit the Discord status message", edit);
                return;
            }
        }

        String createdId = postEmbedReturningId(channel, embed, 15, 3);
        if (createdId != null) {
            synchronized (statusLock) {
                statusMessageId = createdId;
                statusChannelId = targetKey;
            }
            stateSaver.markDirty();
        }
    }

    private void recordRecent(String type, String name) {
        long now = System.currentTimeMillis();
        synchronized (recentLock) {
            RecentEntry last = recent.peekLast();
            if (last != null && last.type().equals(type) && last.name().equalsIgnoreCase(name)
                    && now - last.timestamp() < 5_000L) {
                return;
            }
            recent.addLast(new RecentEntry(now, type, name));
            while (recent.size() > recentLimit) {
                recent.removeFirst();
            }
        }
        stateSaver.markDirty();
    }

    private List<RecentEntry> recentSnapshot(int count) {
        List<RecentEntry> all;
        synchronized (recentLock) {
            all = new ArrayList<>(recent);
        }
        Collections.reverse(all);
        all.sort(Comparator.comparingLong(RecentEntry::timestamp).reversed());
        List<RecentEntry> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (RecentEntry entry : all) {
            if (result.size() >= count) {
                break;
            }
            if (!seen.add(entry.name().toLowerCase(Locale.ROOT))) {
                continue;
            }
            result.add(entry);
        }
        return result;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (!isActive() || shuttingDown) {
            return;
        }
        Player player = event.getPlayer();
        recordRecent("join", player.getName());
        if (joinLeaveActive()) {
            UUID uuid = player.getUniqueId();
            String name = player.getName();
            runAsync(() -> postEmbed(joinLeaveEmbed(true, uuid, name), 15, 3));
        }
        if (chatActive()) {
            warnChatMirror(player);
        }
        if (statusActive()) {
            requestStatusUpdate();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        if (!isActive() || shuttingDown) {
            return;
        }
        Player player = event.getPlayer();
        recordRecent("leave", player.getName());
        if (joinLeaveActive()) {
            UUID uuid = player.getUniqueId();
            String name = player.getName();
            runAsync(() -> postEmbed(joinLeaveEmbed(false, uuid, name), 15, 3));
        }
        if (statusActive()) {
            requestStatusUpdate();
        }
    }

    private void warnChatMirror(Player player) {
        Component hideLink = Component.text("click here", NamedTextColor.WHITE)
                .decorate(TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.runCommand("/discord disable"))
                .hoverEvent(HoverEvent.showText(Component.text(
                        "Click to hide your chat messages from Discord", NamedTextColor.GRAY)));

        Component message = Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(" > ", NamedTextColor.DARK_GRAY))
                .append(Component.text("Heads up! Chat messages here are currently mirrored to ",
                        NamedTextColor.WHITE))
                .append(Component.text(channelDisplay(), NamedTextColor.WHITE));

        String guild = guildName;
        if (guild != null && !guild.isBlank()) {
            message = message
                    .append(Component.text(" in the ", NamedTextColor.WHITE))
                    .append(Component.text("\"" + guild + "\"", NamedTextColor.WHITE))
                    .append(Component.text(" Discord server", NamedTextColor.WHITE));
        } else {
            message = message
                    .append(Component.text(" in the ", NamedTextColor.WHITE))
                    .append(Component.text("Discord server", NamedTextColor.WHITE));
        }

        message = message
                .append(Component.text(". If you would like to hide your messages from Discord, ",
                        NamedTextColor.WHITE))
                .append(hideLink)
                .append(Component.text(", or run ", NamedTextColor.WHITE))
                .append(Component.text("/discord disable", NamedTextColor.WHITE))
                .append(Component.text(".", NamedTextColor.WHITE));
        player.sendMessage(message);
    }

    private JsonObject chatEmbed(UUID uuid, String displayName, boolean hidden, String message) {
        JsonObject embed = new JsonObject();
        JsonObject author = new JsonObject();
        author.addProperty("name", truncate(displayName, 256));
        author.addProperty("icon_url", headUrl(uuid));
        embed.add("author", author);
        if (hidden) {
            embed.addProperty("description", "Message contents hidden.");
            JsonObject footer = new JsonObject();
            footer.addProperty("text", "This user has chosen to keep their messages hidden.");
            embed.add("footer", footer);
        } else {
            embed.addProperty("description", truncate(message, 4000));
        }
        embed.addProperty("color", BRAND_COLOR);
        embed.addProperty("timestamp", Instant.now().toString());
        return embed;
    }

    private JsonObject joinLeaveEmbed(boolean join, UUID uuid, String name) {
        JsonObject embed = new JsonObject();
        JsonObject author = new JsonObject();
        author.addProperty("name", truncate(name, 256));
        author.addProperty("icon_url", headUrl(uuid));
        embed.add("author", author);
        embed.addProperty("description", join ? "joined the server." : "left the server.");
        embed.addProperty("color", join ? JOIN_COLOR : LEAVE_COLOR);
        embed.addProperty("timestamp", Instant.now().toString());
        return embed;
    }

    private JsonObject serverEmbed(String title, String description) {
        JsonObject embed = simpleEmbed(title, description, BRAND_COLOR);
        JsonObject footer = new JsonObject();
        footer.addProperty("text", "c0ral");
        embed.add("footer", footer);
        return embed;
    }

    private JsonObject statusEmbed(List<String> names) {
        StringBuilder description = new StringBuilder();
        description.append("**").append(names.size()).append("** players online");
        if (names.isEmpty()) {
            description.append("\n\nNo players are online.");
        } else {
            description.append("\n\n");
            for (int i = 0; i < names.size(); i++) {
                if (i > 0) {
                    description.append("\n");
                }
                description.append("- ").append(names.get(i));
            }
        }
        JsonObject embed = simpleEmbed("Server Status", truncate(description.toString(), 4000),
                BRAND_COLOR);
        JsonObject footer = new JsonObject();
        footer.addProperty("text", "c0ral");
        embed.add("footer", footer);
        return embed;
    }

    private JsonObject listEmbed(List<String> names) {
        StringBuilder description = new StringBuilder();
        if (names.isEmpty()) {
            description.append("No players are online.");
        } else {
            for (int i = 0; i < names.size(); i++) {
                if (i > 0) {
                    description.append("\n");
                }
                description.append("- ").append(names.get(i));
            }
        }
        return simpleEmbed("Players online (" + names.size() + ")",
                truncate(description.toString(), 4000), BRAND_COLOR);
    }

    private JsonObject recentEmbed(List<RecentEntry> entries) {
        StringBuilder description = new StringBuilder();
        if (entries.isEmpty()) {
            description.append("No recent join or leave activity yet.");
        } else {
            for (int i = 0; i < entries.size(); i++) {
                RecentEntry entry = entries.get(i);
                if (i > 0) {
                    description.append("\n");
                }
                String action = entry.type().equals("join") ? "joined" : "left";
                description.append("- **").append(entry.name()).append("** ").append(action)
                        .append(" <t:").append(entry.timestamp() / 1000L).append(":R>");
            }
        }
        return simpleEmbed("Recent joins and leaves",
                truncate(description.toString(), 4000), BRAND_COLOR);
    }

    private JsonObject simpleEmbed(String title, String description, int color) {
        JsonObject embed = new JsonObject();
        embed.addProperty("title", truncate(title, 256));
        embed.addProperty("description", truncate(description, 4000));
        embed.addProperty("color", color);
        embed.addProperty("timestamp", Instant.now().toString());
        return embed;
    }

    private void postEmbed(JsonObject embed, int timeoutSeconds, int attempts) {
        boolean webhook = usesWebhook();
        String channel = channelId;
        if (!webhook && channel.isBlank()) {
            return;
        }
        postEmbedReturningId(channel, embed, timeoutSeconds, attempts);
    }

    private String postEmbedReturningId(String channel, JsonObject embed, int timeoutSeconds, int attempts) {
        ApiResult response;
        if (usesWebhook()) {
            String separator = webhookUrl.contains("?") ? "&" : "?";
            response = request("POST", webhookUrl + separator + "wait=true",
                    messageBody(embed), null, timeoutSeconds, attempts);
        } else {
            response = api("POST", "/channels/" + channel + "/messages",
                    messageBody(embed), true, timeoutSeconds, attempts);
        }
        if (!response.ok()) {
            logApiFailure("send a message to the Discord channel", response);
            return null;
        }
        JsonObject object = parseObject(response.body());
        if (object == null) {
            return null;
        }
        return stringOrNull(object, "id");
    }

    private ApiResult editEmbed(String channel, String messageId, JsonObject embed) {
        if (usesWebhook()) {
            return request("PATCH", webhookUrl + "/messages/" + messageId,
                    messageBody(embed), null, 15, 3);
        }
        return api("PATCH", "/channels/" + channel + "/messages/" + messageId,
                messageBody(embed), true, 15, 3);
    }

    private JsonObject messageBody(JsonObject embed) {
        JsonObject body = new JsonObject();
        body.add("embeds", embeds(embed));
        body.add("allowed_mentions", allowedMentions());
        return body;
    }

    private static JsonArray embeds(JsonObject embed) {
        JsonArray array = new JsonArray();
        array.add(embed);
        return array;
    }

    private static JsonObject allowedMentions() {
        JsonObject allowed = new JsonObject();
        allowed.add("parse", new JsonArray());
        return allowed;
    }

    private ApiResult api(String method, String path, JsonElement body, boolean auth,
                          int timeoutSeconds, int maxAttempts) {
        String url = "https://discord.com/api/v10" + path;
        return request(method, url, body, auth ? "Bot " + token : null, timeoutSeconds, maxAttempts);
    }

    private ApiResult request(String method, String url, JsonElement body, String authorization,
                              int timeoutSeconds, int maxAttempts) {
        int attempts = Math.max(1, maxAttempts);
        String lastFailure = "request failed";
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(Math.max(1, timeoutSeconds)))
                        .header("User-Agent", userAgent)
                        .header("Accept", "application/json");
                if (body != null) {
                    builder.header("Content-Type", "application/json");
                    builder.method(method, HttpRequest.BodyPublishers.ofString(gson.toJson(body)));
                } else {
                    builder.method(method, HttpRequest.BodyPublishers.noBody());
                }
                if (authorization != null) {
                    builder.header("Authorization", authorization);
                }
                HttpResponse<String> response = http.send(builder.build(),
                        HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status == 429 && attempt < attempts) {
                    long retryMs = parseRetryAfter(response);
                    Thread.sleep(retryMs);
                    continue;
                }
                return new ApiResult(status, response.body());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return new ApiResult(0, "interrupted");
            } catch (Exception ex) {
                lastFailure = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                if (attempt < attempts) {
                    try {
                        Thread.sleep(500L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        return new ApiResult(0, "interrupted");
                    }
                }
            }
        }
        return new ApiResult(0, lastFailure);
    }

    private static long parseRetryAfter(HttpResponse<String> response) {
        long waitMs = 250L;
        String header = response.headers().firstValue("Retry-After").orElse(null);
        if (header != null && !header.isBlank()) {
            try {
                double seconds = Double.parseDouble(header.trim());
                waitMs = Math.round(seconds * 1000.0);
            } catch (NumberFormatException ignored) {
                // Fall back to the body value below.
            }
        } else {
            JsonObject parsed = parseObject(response.body());
            if (parsed != null && parsed.has("retry_after")
                    && parsed.get("retry_after").isJsonPrimitive()) {
                try {
                    waitMs = Math.round(parsed.get("retry_after").getAsDouble() * 1000.0);
                } catch (RuntimeException ignored) {
                    // Use the default wait.
                }
            }
        }
        return Math.max(250L, Math.min(5_000L, waitMs));
    }

    private void logApiFailure(String action, ApiResult response) {
        String detail = response.body() == null ? "" : response.body().trim();
        String message = action + " failed (HTTP " + response.status() + ")"
                + (detail.isBlank() ? "" : ": " + truncate(detail, 200));
        long now = System.currentTimeMillis();
        synchronized (this) {
            if (message.equals(lastApiWarning) && now - lastApiWarningAt < 60_000L) {
                return;
            }
            lastApiWarning = message;
            lastApiWarningAt = now;
        }
        plugin.getLogger().warning("Discord " + message);
    }

    private List<String> onlineNames() {
        List<String> names = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            names.add(online.getName());
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    private void runAsync(Runnable task) {
        if (executor.isShutdown()) {
            return;
        }
        try {
            executor.execute(task);
        } catch (RejectedExecutionException ignored) {
            // Plugin is disabling.
        }
    }

    private void loadHidden() {
        hiddenPlayers.clear();
        if (!Files.exists(hiddenFile)) {
            return;
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(hiddenFile.toFile());
        for (String raw : config.getStringList("hidden")) {
            try {
                hiddenPlayers.add(UUID.fromString(raw));
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping invalid Discord hidden UUID '" + raw + "'.");
            }
        }
    }

    private String serializeHidden() {
        YamlConfiguration config = new YamlConfiguration();
        List<String> listed = hiddenPlayers.stream()
                .map(UUID::toString)
                .sorted()
                .toList();
        config.set("hidden", listed);
        return config.saveToString();
    }

    private void loadState() {
        if (!Files.exists(stateFile)) {
            return;
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(stateFile.toFile());
        String storedMessage = config.getString("status-message-id", null);
        String storedChannel = config.getString("status-channel-id", null);
        synchronized (statusLock) {
            statusMessageId = storedMessage == null || storedMessage.isBlank() ? null : storedMessage;
            statusChannelId = storedChannel == null || storedChannel.isBlank() ? null : storedChannel;
        }
        List<RecentEntry> loaded = new ArrayList<>();
        for (String raw : config.getStringList("recent")) {
            String[] parts = raw.split("\\|", 3);
            if (parts.length != 3) {
                continue;
            }
            try {
                long timestamp = Long.parseLong(parts[0]);
                String type = parts[1];
                String name = parts[2];
                if (!type.equals("join") && !type.equals("leave")) {
                    continue;
                }
                loaded.add(new RecentEntry(timestamp, type, name));
            } catch (NumberFormatException ignored) {
                // Skip malformed entries.
            }
        }
        loaded.sort(Comparator.comparingLong(RecentEntry::timestamp));
        synchronized (recentLock) {
            recent.clear();
            for (RecentEntry entry : loaded) {
                recent.addLast(entry);
                while (recent.size() > recentLimit) {
                    recent.removeFirst();
                }
            }
        }
    }

    private String serializeState() {
        YamlConfiguration config = new YamlConfiguration();
        synchronized (statusLock) {
            if (statusMessageId != null && !statusMessageId.isBlank()) {
                config.set("status-message-id", statusMessageId);
            }
            if (statusChannelId != null && !statusChannelId.isBlank()) {
                config.set("status-channel-id", statusChannelId);
            }
        }
        List<String> serialized = new ArrayList<>();
        synchronized (recentLock) {
            for (RecentEntry entry : recent) {
                serialized.add(entry.timestamp() + "|" + entry.type() + "|" + entry.name());
            }
        }
        config.set("recent", serialized);
        return config.saveToString();
    }

    private static String headUrl(UUID uuid) {
        return "https://mc-heads.net/avatar/" + uuid + "/128";
    }

    static boolean isWebhookUrl(String raw) {
        return normalizeWebhookUrl(raw) != null;
    }

    static String normalizeWebhookUrl(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (!value.regionMatches(true, 0, "https://", 0, 8)
                && !value.regionMatches(true, 0, "http://", 0, 7)) {
            value = "https://" + value;
        }
        try {
            URI uri = URI.create(value);
            String host = uri.getHost();
            if (host == null) {
                return null;
            }
            String lowerHost = host.toLowerCase(Locale.ROOT);
            boolean discordHost = lowerHost.equals("discord.com")
                    || lowerHost.equals("discordapp.com")
                    || lowerHost.endsWith(".discord.com")
                    || lowerHost.endsWith(".discordapp.com");
            if (!discordHost) {
                return null;
            }
            String path = uri.getPath();
            if (path == null) {
                return null;
            }
            Matcher matcher = WEBHOOK_PATH.matcher(path);
            if (!matcher.matches()) {
                return null;
            }
            return "https://discord.com/api/webhooks/" + matcher.group(1) + "/" + matcher.group(2);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        if (value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    private static JsonObject parseObject(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonElement parsed = JsonParser.parseString(body);
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String stringOrNull(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        return element.getAsString();
    }

    private record RecentEntry(long timestamp, String type, String name) {
    }

    private record ApiResult(int status, String body) {
        private boolean ok() {
            return status >= 200 && status < 300;
        }
    }
}

package postworlddiary.c0ral.discord;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.C0ralPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Native Paper dialog wizard for /discord configure. Step 1 sets the bot token, channel ID, and
 * enabled state. Step 2 chooses which Discord features are posted.
 */
public final class DiscordSetupDialog implements Listener {

    private static final Pattern CHANNEL_ID = Pattern.compile("^[0-9]{10,30}$");

    private final C0ralPlugin plugin;
    private final DiscordManager discord;
    private final Map<UUID, Draft> drafts = new HashMap<>();

    public DiscordSetupDialog(C0ralPlugin plugin, DiscordManager discord) {
        this.plugin = plugin;
        this.discord = discord;
    }

    public void open(Player player) {
        Draft draft = Draft.from(plugin.getConfig());
        drafts.put(player.getUniqueId(), draft);
        openConnection(player, draft);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        drafts.remove(event.getPlayer().getUniqueId());
    }

    private void openConnection(Player player, Draft draft) {
        DialogBase base = DialogBase.builder(title(" discord setup - Connection"))
                .canCloseWithEscape(true)
                .body(List.of(
                        DialogBody.plainMessage(Component.text(
                                "Step 1 of 2 - Connection. Bot mode needs a bot token from the Discord "
                                        + "Developer Portal plus a channel ID from Discord. Webhook mode needs "
                                        + "a channel webhook URL from Discord. Webhook mode posts chat, join/leave "
                                        + "notices, server notices, and the live status message, but the /list "
                                        + "and /recent Discord slash commands require a bot token. A webhook URL "
                                        + "pasted into the token field is detected automatically. Secrets are "
                                        + "stored only in config.yml.",
                                NamedTextColor.WHITE), 360)))
                .inputs(List.of(
                        toggle("enabled", "Enable Discord integration", draft.enabled),
                        textInput("token", "Bot token (leave blank to keep the saved token)",
                                draft.typedToken, 120, 360),
                        textInput("channel_id", "Discord channel ID (bot mode only)",
                                draft.channelId, 32, 360),
                        textInput("webhook_url", "Discord webhook URL (leave blank to keep saved webhook)",
                                draft.typedWebhook, 300, 360)))
                .build();

        ActionButton next = ActionButton.create(
                Component.text("Next", NamedTextColor.GREEN),
                Component.text("Continue to Discord feature settings."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    Draft current = drafts.get(p.getUniqueId());
                    if (current == null) {
                        return;
                    }
                    current.enabled = Boolean.TRUE.equals(view.getBoolean("enabled"));
                    String typedToken = trimToEmpty(view.getText("token"));
                    String typedWebhook = trimToEmpty(view.getText("webhook_url"));
                    if (!typedToken.isEmpty() && DiscordManager.isWebhookUrl(typedToken)) {
                        if (typedWebhook.isEmpty()) {
                            typedWebhook = typedToken;
                        }
                        typedToken = "";
                    }
                    if (!typedToken.isEmpty() && !typedWebhook.isEmpty()) {
                        p.sendMessage(Component.text(
                                "Enter either a bot token or a webhook URL, not both.",
                                NamedTextColor.RED));
                        openConnection(p, current);
                        return;
                    }
                    if (!typedToken.isEmpty()) {
                        current.typedToken = typedToken;
                        current.typedWebhook = "";
                        current.useWebhook = false;
                    } else if (!typedWebhook.isEmpty()) {
                        String normalized = DiscordManager.normalizeWebhookUrl(typedWebhook);
                        if (normalized == null) {
                            p.sendMessage(Component.text(
                                    "Enter a valid Discord webhook URL like "
                                            + "https://discord.com/api/webhooks/<id>/<token>.",
                                    NamedTextColor.RED));
                            openConnection(p, current);
                            return;
                        }
                        current.typedWebhook = normalized;
                        current.useWebhook = true;
                    }
                    current.channelId = trimToEmpty(view.getText("channel_id"));

                    String effectiveToken = current.typedToken.isEmpty()
                            ? current.existingToken : current.typedToken;
                    String effectiveWebhook = current.typedWebhook.isEmpty()
                            ? current.existingWebhook : current.typedWebhook;
                    if (current.enabled) {
                        if (current.useWebhook) {
                            if (effectiveWebhook.isEmpty()) {
                                p.sendMessage(Component.text(
                                        "Enter a Discord webhook URL, or switch to bot mode with a token "
                                                + "and channel ID.",
                                        NamedTextColor.RED));
                                openConnection(p, current);
                                return;
                            }
                        } else {
                            if (effectiveToken.isEmpty()) {
                                p.sendMessage(Component.text(
                                        "Enter a Discord bot token, or use a webhook URL instead.",
                                        NamedTextColor.RED));
                                openConnection(p, current);
                                return;
                            }
                            if (current.channelId.isEmpty()) {
                                p.sendMessage(Component.text(
                                        "Enter the Discord channel ID where c0ral should post messages.",
                                        NamedTextColor.RED));
                                openConnection(p, current);
                                return;
                            }
                        }
                    }
                    if (!current.channelId.isEmpty() && !CHANNEL_ID.matcher(current.channelId).matches()) {
                        p.sendMessage(Component.text(
                                "The Discord channel ID must be a number from 10 to 30 digits. "
                                        + "Right-click the channel in Discord with Developer Mode on "
                                        + "and choose Copy Channel ID.",
                                NamedTextColor.RED));
                        openConnection(p, current);
                        return;
                    }
                    openFeatures(p, current);
                }, once()));

        ActionButton cancel = ActionButton.create(
                Component.text("Cancel", NamedTextColor.WHITE),
                Component.text("Close without saving Discord settings."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        drafts.remove(p.getUniqueId());
                        p.closeDialog();
                        p.sendMessage(brand(" Discord setup cancelled.", NamedTextColor.WHITE));
                    }
                }, once()));

        show(player, base, DialogType.confirmation(next, cancel));
    }

    private void openFeatures(Player player, Draft draft) {
        DialogBase base = DialogBase.builder(title(" discord setup - Features"))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Step 2 of 2 - Features. Choose what c0ral sends to Discord. The /list and "
                                + "/recent slash commands are registered automatically when the bot "
                                + "connects. Only log join/leave ignores chat mirroring, server "
                                + "start/stop notices, and the live status message. Showing Discord "
                                + "messages in Minecraft only works while Forward in-game chat is on, "
                                + "and it needs bot mode with Message Content Intent enabled in the "
                                + "Discord Developer Portal.",
                        NamedTextColor.WHITE), 360)))
                .inputs(List.of(
                        toggle("only_join_leave", "Only log join/leave events",
                                draft.onlyJoinLeave),
                        toggle("forward_chat", "Forward in-game chat to Discord",
                                draft.forwardChat),
                        toggle("forward_discord_to_mc", "Show Discord messages in Minecraft chat (needs forward chat and bot mode)",
                                draft.discordToMinecraft),
                        toggle("join_leave", "Post player join and leave messages",
                                draft.joinLeave),
                        toggle("server_status", "Post server start and stop messages",
                                draft.serverStatus),
                        toggle("status_message", "Edit one live online-players status message",
                                draft.statusMessage)))
                .build();

        ActionButton save = ActionButton.create(
                Component.text("Save", NamedTextColor.GREEN),
                Component.text("Save Discord settings and reconnect."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    Draft current = drafts.remove(p.getUniqueId());
                    if (current == null) {
                        return;
                    }
                    current.onlyJoinLeave = Boolean.TRUE.equals(view.getBoolean("only_join_leave"));
                    current.forwardChat = Boolean.TRUE.equals(view.getBoolean("forward_chat"));
                    current.discordToMinecraft = Boolean.TRUE.equals(view.getBoolean("forward_discord_to_mc"));
                    current.joinLeave = Boolean.TRUE.equals(view.getBoolean("join_leave"));
                    current.serverStatus = Boolean.TRUE.equals(view.getBoolean("server_status"));
                    current.statusMessage = Boolean.TRUE.equals(view.getBoolean("status_message"));
                    apply(current);
                    p.closeDialog();
                    if (current.enabled && current.useWebhook) {
                        p.sendMessage(brand(" Discord settings saved. Using webhook mode; Discord "
                                + "/list and /recent require a bot token.", NamedTextColor.GREEN));
                        if (current.discordToMinecraft) {
                            p.sendMessage(brand(" Webhook mode cannot read Discord messages. Switch "
                                    + "to bot mode to show Discord chat in Minecraft.", NamedTextColor.YELLOW));
                        }
                    } else if (current.enabled) {
                        p.sendMessage(brand(" Discord settings saved. Connecting the bot now.",
                                NamedTextColor.GREEN));
                    } else {
                        p.sendMessage(brand(" Discord settings saved. Discord integration is disabled.",
                                NamedTextColor.GREEN));
                    }
                    if (current.enabled && current.discordToMinecraft && !current.forwardChat) {
                        p.sendMessage(brand(" Show Discord messages in Minecraft stays off until "
                                + "Forward in-game chat to Discord is enabled.", NamedTextColor.YELLOW));
                    }
                }, once()));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.WHITE),
                Component.text("Return to the connection step."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        Draft current = drafts.get(p.getUniqueId());
                        if (current == null) {
                            return;
                        }
                        current.onlyJoinLeave = Boolean.TRUE.equals(view.getBoolean("only_join_leave"));
                        current.forwardChat = Boolean.TRUE.equals(view.getBoolean("forward_chat"));
                        current.discordToMinecraft = Boolean.TRUE.equals(view.getBoolean("forward_discord_to_mc"));
                        current.joinLeave = Boolean.TRUE.equals(view.getBoolean("join_leave"));
                        current.serverStatus = Boolean.TRUE.equals(view.getBoolean("server_status"));
                        current.statusMessage = Boolean.TRUE.equals(view.getBoolean("status_message"));
                        openConnection(p, current);
                    }
                }, once()));

        show(player, base, DialogType.confirmation(save, back));
    }

    private void apply(Draft draft) {
        FileConfiguration config = plugin.getConfig();
        config.set("discord.enabled", draft.enabled);
        if (draft.useWebhook) {
            String webhook = draft.typedWebhook.isEmpty()
                    ? draft.existingWebhook : draft.typedWebhook;
            if (!webhook.isEmpty()) {
                config.set("discord.webhook-url", webhook);
            }
            config.set("discord.token", "");
        } else {
            String token = draft.typedToken.isEmpty() ? draft.existingToken : draft.typedToken;
            if (!token.isEmpty()) {
                config.set("discord.token", token);
            }
            config.set("discord.webhook-url", "");
        }
        config.set("discord.channel-id", draft.channelId);
        config.set("discord.only-join-leave", draft.onlyJoinLeave);
        config.set("discord.chat.enabled", draft.forwardChat);
        config.set("discord.chat.from-discord", draft.discordToMinecraft);
        config.set("discord.join-leave.enabled", draft.joinLeave);
        config.set("discord.server-status", draft.serverStatus);
        config.set("discord.status-message.enabled", draft.statusMessage);
        plugin.saveConfig();
        discord.reload();
    }

    private static DialogInput toggle(String key, String label, boolean initial) {
        return DialogInput.bool(key, Component.text(label))
                .initial(initial)
                .onTrue("On")
                .onFalse("Off")
                .build();
    }

    private static DialogInput textInput(String key, String label, String initial, int maxLength,
                                         int width) {
        return DialogInput.text(key, Component.text(label))
                .width(width)
                .initial(initial == null ? "" : initial)
                .maxLength(maxLength)
                .build();
    }

    private static Component title(String text) {
        return Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(text, NamedTextColor.WHITE));
    }

    private static Component brand(String text, NamedTextColor color) {
        return Component.text("c0ral", C0ralColors.BRAND).append(Component.text(text, color));
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static ClickCallback.Options once() {
        return ClickCallback.Options.builder().uses(1).build();
    }

    private static void show(Player player, DialogBase base, DialogType type) {
        player.showDialog(Dialog.create(builder -> builder.empty().base(base).type(type)));
    }

    private static final class Draft {
        private boolean enabled;
        private String existingToken = "";
        private String typedToken = "";
        private String existingWebhook = "";
        private String typedWebhook = "";
        private boolean useWebhook;
        private String channelId = "";
        private boolean onlyJoinLeave;
        private boolean forwardChat;
        private boolean discordToMinecraft;
        private boolean joinLeave = true;
        private boolean serverStatus = true;
        private boolean statusMessage;

        private static Draft from(FileConfiguration config) {
            Draft draft = new Draft();
            draft.enabled = config.getBoolean("discord.enabled", false);
            String token = config.getString("discord.token", "");
            token = token == null ? "" : token.trim();
            String webhook = config.getString("discord.webhook-url", "");
            webhook = webhook == null ? "" : webhook.trim();
            if (DiscordManager.isWebhookUrl(token)) {
                if (webhook.isEmpty()) {
                    webhook = token;
                }
                token = "";
            }
            String normalizedWebhook = DiscordManager.normalizeWebhookUrl(webhook);
            draft.existingToken = token;
            draft.existingWebhook = normalizedWebhook == null ? "" : normalizedWebhook;
            String channel = config.getString("discord.channel-id", "");
            draft.channelId = channel == null ? "" : channel.trim();
            draft.useWebhook = !draft.existingWebhook.isEmpty()
                    && (draft.existingToken.isEmpty() || draft.channelId.isEmpty());
            draft.onlyJoinLeave = config.getBoolean("discord.only-join-leave", false);
            draft.forwardChat = config.getBoolean("discord.chat.enabled", false);
            draft.discordToMinecraft = config.getBoolean("discord.chat.from-discord", false);
            draft.joinLeave = config.getBoolean("discord.join-leave.enabled", true);
            draft.serverStatus = config.getBoolean("discord.server-status", true);
            draft.statusMessage = config.getBoolean("discord.status-message.enabled", false);
            return draft;
        }
    }
}

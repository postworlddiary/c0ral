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
                                "Step 1 of 2 - Discord bot connection. Create a bot in the Discord "
                                        + "Developer Portal, invite it to your server with the bot and "
                                        + "applications.commands scopes plus Send Messages and Embed "
                                        + "Links permissions, then paste its bot token and the target "
                                        + "channel ID here. The token is stored only in config.yml.",
                                NamedTextColor.WHITE), 360)))
                .inputs(List.of(
                        toggle("enabled", "Enable Discord integration", draft.enabled),
                        textInput("token", "Bot token (leave blank to keep the saved token)",
                                draft.typedToken, 120, 360),
                        textInput("channel_id", "Discord channel ID",
                                draft.channelId, 32, 360)))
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
                    if (!typedToken.isEmpty()) {
                        current.typedToken = typedToken;
                    }
                    current.channelId = trimToEmpty(view.getText("channel_id"));

                    if (current.enabled && current.resolvedToken().isEmpty()) {
                        p.sendMessage(Component.text(
                                "Enter a Discord bot token, or keep an existing saved token.",
                                NamedTextColor.RED));
                        openConnection(p, current);
                        return;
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
                    if (current.enabled && current.channelId.isEmpty()) {
                        p.sendMessage(Component.text(
                                "Enter the Discord channel ID where c0ral should post messages.",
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
                                + "start/stop notices, and the live status message.",
                        NamedTextColor.WHITE), 360)))
                .inputs(List.of(
                        toggle("only_join_leave", "Only log join/leave events",
                                draft.onlyJoinLeave),
                        toggle("forward_chat", "Forward in-game chat to Discord",
                                draft.forwardChat),
                        toggle("join_leave", "Post player join and leave messages",
                                draft.joinLeave),
                        toggle("server_status", "Post server start and stop messages",
                                draft.serverStatus),
                        toggle("status_message", "Edit one live online-players status message",
                                draft.statusMessage)))
                .build();

        ActionButton save = ActionButton.create(
                Component.text("Save", NamedTextColor.GREEN),
                Component.text("Save Discord settings and reconnect the bot."),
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
                    current.joinLeave = Boolean.TRUE.equals(view.getBoolean("join_leave"));
                    current.serverStatus = Boolean.TRUE.equals(view.getBoolean("server_status"));
                    current.statusMessage = Boolean.TRUE.equals(view.getBoolean("status_message"));
                    apply(current);
                    p.closeDialog();
                    if (current.enabled) {
                        p.sendMessage(brand(" Discord settings saved. Connecting the bot now.",
                                NamedTextColor.GREEN));
                    } else {
                        p.sendMessage(brand(" Discord settings saved. Discord integration is disabled.",
                                NamedTextColor.GREEN));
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
        String token = draft.typedToken.isEmpty() ? draft.existingToken : draft.typedToken;
        if (!token.isEmpty()) {
            config.set("discord.token", token);
        }
        config.set("discord.channel-id", draft.channelId);
        config.set("discord.only-join-leave", draft.onlyJoinLeave);
        config.set("discord.chat.enabled", draft.forwardChat);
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
        private String channelId = "";
        private boolean onlyJoinLeave;
        private boolean forwardChat;
        private boolean joinLeave = true;
        private boolean serverStatus = true;
        private boolean statusMessage;

        private String resolvedToken() {
            return typedToken.isEmpty() ? existingToken : typedToken;
        }

        private static Draft from(FileConfiguration config) {
            Draft draft = new Draft();
            draft.enabled = config.getBoolean("discord.enabled", false);
            String token = config.getString("discord.token", "");
            draft.existingToken = token == null ? "" : token.trim();
            String channel = config.getString("discord.channel-id", "");
            draft.channelId = channel == null ? "" : channel.trim();
            draft.onlyJoinLeave = config.getBoolean("discord.only-join-leave", false);
            draft.forwardChat = config.getBoolean("discord.chat.enabled", false);
            draft.joinLeave = config.getBoolean("discord.join-leave.enabled", true);
            draft.serverStatus = config.getBoolean("discord.server-status", true);
            draft.statusMessage = config.getBoolean("discord.status-message.enabled", false);
            return draft;
        }
    }
}

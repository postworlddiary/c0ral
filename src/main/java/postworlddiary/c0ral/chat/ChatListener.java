package postworlddiary.c0ral.chat;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.discord.DiscordManager;
import postworlddiary.c0ral.moderation.ModerationManager;
import postworlddiary.c0ral.moderation.ModerationMessages;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.text.LegacyText;

import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Forces every player chat message through a renderer that prepends the sender's player head
 * (the native 1.21.9+ chat object feature) and uses their nickname. The head and sender prefix
 * are built once per message and cached per player instead of once per viewer.
 */
public final class ChatListener implements Listener {

    private static final Pattern URL_PATTERN = Pattern.compile(
            "(?i)(?:https?://|www\\.)[^\\s<>]+");
    private static final char URL_AMPERSAND = '\uE000';
    private static final String TRAILING_PUNCTUATION = ".,!?;:)]}";
    private static final TextReplacementConfig LINK_REPLACEMENT = TextReplacementConfig.builder()
            .match(URL_PATTERN)
            .replacement((match, builder) -> {
                String raw = match.group().replace(URL_AMPERSAND, '&');
                int end = raw.length();
                while (end > 0 && TRAILING_PUNCTUATION.indexOf(raw.charAt(end - 1)) >= 0) {
                    end--;
                }
                if (end == 0) {
                    return Component.text(raw);
                }
                String url = raw.substring(0, end);
                String trailing = raw.substring(end);
                String lower = url.toLowerCase(Locale.ROOT);
                String target = lower.startsWith("http://") || lower.startsWith("https://")
                        ? url
                        : "https://" + url;
                Component link = Component.text(url)
                        .decorate(TextDecoration.UNDERLINED)
                        .clickEvent(ClickEvent.openUrl(target))
                        .hoverEvent(HoverEvent.showText(
                                Component.text("Click to open: " + target, NamedTextColor.GRAY)));
                if (trailing.isEmpty()) {
                    return link;
                }
                return Component.empty().append(link).append(Component.text(trailing));
            })
            .build();

    private final C0ralPlugin plugin;
    private final NicknameManager nicknames;
    private final AfkManager afk;
    private final PlayerHeadRenderer heads;
    private final ModerationManager moderation;
    private final DiscordManager discord;

    public ChatListener(C0ralPlugin plugin, NicknameManager nicknames, AfkManager afk,
                        PlayerHeadRenderer heads, ModerationManager moderation,
                        DiscordManager discord) {
        this.plugin = plugin;
        this.nicknames = nicknames;
        this.afk = afk;
        this.heads = heads;
        this.moderation = moderation;
        this.discord = discord;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player source = event.getPlayer();
        ModerationManager.Action mute = moderation.activeMute(source.getUniqueId());
        if (mute != null) {
            event.setCancelled(true);
            Component notice = ModerationMessages.mutedScreen(mute);
            Bukkit.getScheduler().runTask(plugin, () -> source.sendMessage(notice));
            return;
        }
        boolean playerHeads = plugin.getConfig().getBoolean("chat.player-heads", false);
        boolean afk = this.afk.isAfk(source);
        this.afk.markChat(source);

        Component eventMessage = event.message();
        if (eventMessage.equals(event.originalMessage())) {
            String plain = PlainTextComponentSerializer.plainText().serialize(eventMessage);
            if (plain.indexOf('&') >= 0 || plain.indexOf('\u00A7') >= 0) {
                eventMessage = legacyMessage(plain);
                event.message(eventMessage);
            }
        }
        this.discord.onChat(source, eventMessage);

        Component base = Component.empty();
        if (playerHeads) {
            base = base.append(heads.playerHead(source)).append(Component.space());
        }
        if (afk) {
            base = base.append(Component.text("[AFK] ", NamedTextColor.GRAY));
        }
        Component prefix = nicknames.chatPrefix(source);
        if (prefix != null) {
            base = base.append(prefix).append(Component.space());
        }
        Component sender = base
                .append(Component.text("<", NamedTextColor.GRAY))
                .append(nicknames.chatName(source))
                .append(Component.text("> ", NamedTextColor.GRAY));

        event.renderer((chatSource, sourceDisplayName, message, viewer) ->
                sender.append(linkify(message.colorIfAbsent(NamedTextColor.WHITE))));
    }

    public static Component linkify(Component message) {
        return message.replaceText(LINK_REPLACEMENT);
    }

    /**
     * Parses legacy color codes while leaving ampersands inside URLs untouched for linkify.
     */
    public static Component legacyMessage(String input) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        Matcher matcher = URL_PATTERN.matcher(input);
        StringBuilder protectedText = new StringBuilder(input.length());
        int last = 0;
        while (matcher.find()) {
            protectedText.append(input, last, matcher.start());
            protectedText.append(matcher.group().replace('&', URL_AMPERSAND));
            last = matcher.end();
        }
        protectedText.append(input, last, input.length());
        return LegacyText.parse(protectedText.toString());
    }

    public static Component legacyMessageAndLinkify(String input) {
        return linkify(legacyMessage(input));
    }

    public void invalidateHead(UUID uuid) {
        heads.invalidate(uuid);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        heads.invalidate(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        heads.invalidate(event.getPlayer().getUniqueId());
    }
}

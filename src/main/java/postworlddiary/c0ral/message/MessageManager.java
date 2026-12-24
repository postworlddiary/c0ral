package postworlddiary.c0ral.message;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import postworlddiary.c0ral.chat.ChatListener;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles private /msg messages and remembers each player's last conversation partner for /r.
 */
public final class MessageManager {

    private final Map<UUID, UUID> lastReply = new ConcurrentHashMap<>();

    public void send(CommandSender sender, Player target, String rawMessage) {
        Component body = ChatListener.legacyMessageAndLinkify(rawMessage)
                .colorIfAbsent(NamedTextColor.WHITE);
        Component senderName = Component.text(sender.getName(), NamedTextColor.WHITE);
        Component targetName = Component.text(target.getName(), NamedTextColor.WHITE);
        Component you = Component.text("You", NamedTextColor.WHITE);

        sender.sendMessage(format(you, targetName, body));
        target.sendMessage(format(senderName, you, body));

        if (sender instanceof Player player) {
            recordReply(player.getUniqueId(), target.getUniqueId());
        }
    }

    public UUID lastPartner(UUID player) {
        return lastReply.get(player);
    }

    public void recordReply(UUID player, UUID partner) {
        lastReply.put(player, partner);
        lastReply.put(partner, player);
    }

    private static Component format(Component from, Component to, Component message) {
        return Component.text("[", NamedTextColor.DARK_GRAY)
                .append(from)
                .append(Component.text(" -> ", NamedTextColor.GRAY))
                .append(to)
                .append(Component.text("] ", NamedTextColor.DARK_GRAY))
                .append(message);
    }
}

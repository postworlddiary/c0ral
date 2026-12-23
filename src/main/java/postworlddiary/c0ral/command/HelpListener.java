package postworlddiary.c0ral.command;

import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Locale;

/**
 * Routes /help c0ral, /help coral, /help role, /help moderation, /help visitor, and
 * /help &lt;command&gt; to c0ral's detailed help pages.
 */
public final class HelpListener implements Listener {

    private final RoleManager roles;

    public HelpListener(RoleManager roles) {
        this.roles = roles;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        String[] parts = event.getMessage().trim().split("\\s+");
        if (parts.length != 2 || !parts[0].equalsIgnoreCase("/help")) {
            return;
        }

        String topic = parts[1].toLowerCase(Locale.ROOT);
        Component page = C0ralHelp.helpForTopic(topic, roles.isVisitorModeEnabled());
        if (page == null) {
            return;
        }

        event.setCancelled(true);
        event.getPlayer().sendMessage(page);
    }
}

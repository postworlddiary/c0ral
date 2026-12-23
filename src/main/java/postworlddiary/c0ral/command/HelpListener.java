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
        String message = event.getMessage().trim();
        if (message.length() <= 6 || !message.regionMatches(true, 0, "/help ", 0, 6)) {
            return;
        }
        String topic = message.substring(6).trim();
        if (topic.isEmpty() || topic.indexOf(' ') >= 0) {
            return;
        }

        Component page = C0ralHelp.helpForTopic(topic.toLowerCase(Locale.ROOT),
                roles.isVisitorModeEnabled());
        if (page == null) {
            return;
        }

        event.setCancelled(true);
        event.getPlayer().sendMessage(page);
    }
}

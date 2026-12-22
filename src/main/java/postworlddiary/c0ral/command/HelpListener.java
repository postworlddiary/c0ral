package postworlddiary.c0ral.command;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Locale;

/**
 * Routes /help c0ral, /help coral, /help role, and visitor help topics to c0ral help pages.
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
        if (topic.equals("visitor") || topic.equals("gate")) {
            event.setCancelled(true);
            if (!roles.isVisitorModeEnabled()) {
                event.getPlayer().sendMessage(net.kyori.adventure.text.Component.text(
                        "Visitor mode is disabled. Enable it in /c0ral setup or set visitor-mode.enabled: true in config.yml.",
                        net.kyori.adventure.text.format.NamedTextColor.RED));
            } else {
                event.getPlayer().sendMessage(C0ralHelp.visitorComponent());
            }
            return;
        }
        if (topic.equals("moderation") || topic.equals("mod")) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(C0ralHelp.moderationComponent());
            return;
        }
        if (topic.equals("role") || topic.equals("roles")) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(C0ralHelp.roleComponent());
            return;
        }
        if (!topic.equals("c0ral") && !topic.equals("coral")) {
            return;
        }

        event.setCancelled(true);
        event.getPlayer().sendMessage(C0ralHelp.component(roles.isVisitorModeEnabled()));
    }
}

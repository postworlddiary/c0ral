package postworlddiary.c0ral.command;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Locale;

/**
 * Routes /help c0ral and /help coral to the same help page as /c0ral.
 */
public final class HelpListener implements Listener {

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        String[] parts = event.getMessage().trim().split("\\s+");
        if (parts.length != 2 || !parts[0].equalsIgnoreCase("/help")) {
            return;
        }

        String topic = parts[1].toLowerCase(Locale.ROOT);
        if (!topic.equals("c0ral") && !topic.equals("coral")) {
            return;
        }

        event.setCancelled(true);
        event.getPlayer().sendMessage(C0ralHelp.component());
    }
}

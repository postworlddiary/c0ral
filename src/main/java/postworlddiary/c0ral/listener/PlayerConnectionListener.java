package postworlddiary.c0ral.listener;

import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.skin.SkinManager;
import postworlddiary.c0ral.tablist.TablistManager;
import com.destroystokyo.paper.profile.PlayerProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Applies nicknames and skins on join, records profile timestamps, and refreshes the player count.
 */
public final class PlayerConnectionListener implements Listener {

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final NicknameManager nicknames;
    private final TablistManager tablist;
    private final ProfileManager profiles;
    private final SkinManager skins;

    public PlayerConnectionListener(C0ralPlugin plugin, RoleManager roles, NicknameManager nicknames,
                                    TablistManager tablist, ProfileManager profiles, SkinManager skins) {
        this.plugin = plugin;
        this.roles = roles;
        this.nicknames = nicknames;
        this.tablist = tablist;
        this.profiles = profiles;
        this.skins = skins;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }

        PlayerProfile profile = event.getPlayerProfile();
        PlayerProfile updated = skins.addSkin(event.getName(), profile);
        if (updated != profile) {
            event.setPlayerProfile(updated);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        boolean returningPlayer = profiles.get(player.getUniqueId()) != null;
        boolean newVisitor = roles.handleJoin(player, returningPlayer);
        nicknames.apply(player);
        profiles.recordJoin(player);
        skins.applySkin(player);
        plugin.getServer().getScheduler().runTask(plugin, tablist::updateAll);
        if (newVisitor) {
            notifyStaffNewVisitor(player);
        }
    }

    private void notifyStaffNewVisitor(Player visitor) {
        String name = visitor.getName();
        Component message = Component.text("New visitor ", NamedTextColor.GRAY)
                .append(Component.text(name, NamedTextColor.BLUE))
                .append(Component.text(" joined. Use /visitor " + name
                        + " off to whitelist them.", NamedTextColor.GRAY));
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (roles.hasPermission(online, "c0ral.admin.alerts")) {
                online.sendMessage(message);
            }
        }
        plugin.getLogger().info("New visitor " + name + " joined.");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        profiles.recordQuit(event.getPlayer());
        if (!plugin.isEnabled()) {
            return;
        }
        // Run on the next tick so the online count already excludes the player who left.
        plugin.getServer().getScheduler().runTask(plugin, tablist::updateAll);
    }
}

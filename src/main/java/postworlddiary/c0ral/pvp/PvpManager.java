package postworlddiary.c0ral.pvp;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Opt-in PvP with harmless player kills. Both players must have /pvp on to damage each other.
 * When a player dies to another opted-in player, nothing drops, the respawn is immediate at the
 * death location, and inventory, hunger, and XP are restored.
 */
public final class PvpManager implements Listener {

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final Map<UUID, PendingRespawn> pendingRespawns = new HashMap<>();

    public PvpManager(C0ralPlugin plugin, RoleManager roles) {
        this.plugin = plugin;
        this.roles = roles;
    }

    public boolean isSystemEnabled() {
        return plugin.getConfig().getBoolean("pvp.enabled", true);
    }

    public boolean isPvpActive(Player player) {
        return isSystemEnabled()
                && !roles.isVisitor(player)
                && roles.isPvpEnabled(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (!isSystemEnabled()) {
            return;
        }
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = attackerOf(event.getDamager());
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        if (!isPvpActive(victim) || !isPvpActive(attacker)) {
            event.setCancelled(true);
        }
    }

    private Player attackerOf(org.bukkit.entity.Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile
                && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (!isSystemEnabled()) {
            return;
        }
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) {
            return;
        }
        if (!isPvpActive(victim) || !isPvpActive(killer)) {
            return;
        }

        PlayerInventory inventory = victim.getInventory();
        PendingRespawn data = new PendingRespawn(
                victim.getLocation().clone(),
                cloneContents(inventory.getContents()),
                cloneContents(inventory.getArmorContents()),
                inventory.getItemInOffHand().clone(),
                victim.getFoodLevel(),
                victim.getSaturation(),
                victim.getExhaustion(),
                victim.getLevel(),
                victim.getExp());
        pendingRespawns.put(victim.getUniqueId(), data);

        event.setKeepInventory(true);
        event.setKeepLevel(true);
        event.setShouldDropExperience(false);
        event.setDroppedExp(0);
        event.getDrops().clear();

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (victim.isOnline() && victim.isDead()) {
                victim.spigot().respawn();
            } else {
                pendingRespawns.remove(victim.getUniqueId());
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        PendingRespawn data = pendingRespawns.remove(player.getUniqueId());
        if (data == null) {
            return;
        }
        event.setRespawnLocation(data.location());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            PlayerInventory inventory = player.getInventory();
            inventory.setContents(data.contents());
            inventory.setArmorContents(data.armor());
            inventory.setItemInOffHand(data.offhand());
            player.updateInventory();
            player.setFoodLevel(data.foodLevel());
            player.setSaturation(data.saturation());
            player.setExhaustion(data.exhaustion());
            player.setLevel(data.level());
            player.setExp(data.exp());
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingRespawns.remove(event.getPlayer().getUniqueId());
    }

    private static ItemStack[] cloneContents(ItemStack[] contents) {
        ItemStack[] copy = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            copy[i] = contents[i] == null ? null : contents[i].clone();
        }
        return copy;
    }

    private record PendingRespawn(Location location, ItemStack[] contents, ItemStack[] armor,
                                  ItemStack offhand, int foodLevel, float saturation, float exhaustion,
                                  int level, float exp) {
    }
}

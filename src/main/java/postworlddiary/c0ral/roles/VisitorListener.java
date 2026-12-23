package postworlddiary.c0ral.roles;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps visitors harmless: no damage, no block changes, no containers, no pickups or crafting.
 * Dropping items (Q) is deliberately left alone so visitors can throw away what they already have.
 */
public final class VisitorListener implements Listener {

    private final RoleManager roles;
    private final Map<UUID, LongOpenHashSet> generatedCache = new HashMap<>();
    private final Map<UUID, Long> lastChunkNotice = new HashMap<>();
    private final Map<UUID, BlockedChunk> blockedChunks = new HashMap<>();

    public VisitorListener(RoleManager roles) {
        this.roles = roles;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (!roles.isVisitor(player)) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || to.getWorld() == null) {
            return;
        }
        if (from.getWorld() == to.getWorld()
                && (from.getBlockX() >> 4) == (to.getBlockX() >> 4)
                && (from.getBlockZ() >> 4) == (to.getBlockZ() >> 4)) {
            return;
        }
        int chunkX = to.getBlockX() >> 4;
        int chunkZ = to.getBlockZ() >> 4;
        UUID uuid = player.getUniqueId();
        long chunkKey = (((long) chunkX) << 32) ^ (chunkZ & 0xFFFFFFFFL);
        long now = System.currentTimeMillis();
        BlockedChunk blocked = blockedChunks.get(uuid);
        if (blocked != null && blocked.chunkKey == chunkKey && now - blocked.checkedAt < 1000L) {
            event.setCancelled(true);
            notifyBlocked(player, now);
            return;
        }
        if (isGeneratedArea(to.getWorld(), chunkX, chunkZ)) {
            blockedChunks.remove(uuid);
            return;
        }
        blockedChunks.put(uuid, new BlockedChunk(chunkKey, now));
        event.setCancelled(true);
        notifyBlocked(player, now);
    }

    private void notifyBlocked(Player player, long now) {
        Long last = lastChunkNotice.get(player.getUniqueId());
        if (last == null || now - last >= 3000L) {
            lastChunkNotice.put(player.getUniqueId(), now);
            player.sendActionBar(Component.text(
                    "Visitors cannot enter unexplored chunks.", NamedTextColor.RED));
        }
    }

    private boolean isGeneratedArea(World world, int centerX, int centerZ) {
        int radius = Math.max(1, Math.max(Bukkit.getViewDistance(), Bukkit.getSimulationDistance()));
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (!isChunkGenerated(world, centerX + dx, centerZ + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isChunkGenerated(World world, int chunkX, int chunkZ) {
        LongOpenHashSet cache = generatedCache.computeIfAbsent(
                world.getUID(), id -> new LongOpenHashSet());
        long key = (((long) chunkX) << 32) ^ (chunkZ & 0xFFFFFFFFL);
        if (cache.contains(key)) {
            return true;
        }
        if (world.isChunkLoaded(chunkX, chunkZ)) {
            cache.add(key);
            return true;
        }
        if (!world.isChunkGenerated(chunkX, chunkZ)) {
            return false;
        }
        cache.add(key);
        return true;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        lastChunkNotice.remove(uuid);
        blockedChunks.remove(uuid);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && roles.isVisitor(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player damager && roles.isVisitor(damager)) {
            event.setCancelled(true);
            return;
        }
        if (event.getDamager() instanceof Projectile projectile
                && projectile.getShooter() instanceof Player shooter
                && roles.isVisitor(shooter)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player && roles.isVisitor(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (roles.isVisitor(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (roles.isVisitor(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (roles.isVisitor(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (roles.isVisitor(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player && roles.isVisitor(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && roles.isVisitor(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && roles.isVisitor(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (event.getWhoClicked() instanceof Player player && roles.isVisitor(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && roles.isVisitor(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (roles.isVisitor(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (roles.isVisitor(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShear(PlayerShearEntityEvent event) {
        if (roles.isVisitor(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    private record BlockedChunk(long chunkKey, long checkedAt) {
    }
}

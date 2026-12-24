package postworlddiary.c0ral.locker;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.monitor.MonitorManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.storage.DebouncedFileSaver;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Container locking. Players toggle locker mode with /locker and right-click their own placed
 * chests, barrels, or shulker boxes to lock or unlock them. Other players are blocked unless the
 * owner trusts them with /l allow &lt;user&gt;, while staff with c0ral.locker.admin can always open.
 */
public final class LockerManager implements Listener {

    private static final String ADMIN_PERMISSION = "c0ral.locker.admin";

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final MonitorManager monitor;
    private final Path file;
    private final DebouncedFileSaver saver;
    private final Map<UUID, Long2ObjectMap<UUID>> locked = new HashMap<>();
    private final Map<UUID, Set<UUID>> trusted = new HashMap<>();
    private final Set<UUID> lockerMode = new HashSet<>();

    public LockerManager(C0ralPlugin plugin, RoleManager roles, MonitorManager monitor) {
        this.plugin = plugin;
        this.roles = roles;
        this.monitor = monitor;
        this.file = plugin.getDataFolder().toPath().resolve("locker.yml");
        this.saver = new DebouncedFileSaver(plugin, file, "locker.yml", this::serialize);
    }

    public void load() {
        locked.clear();
        trusted.clear();
        lockerMode.clear();
        if (!Files.exists(file)) {
            return;
        }

        try {
            YamlConfiguration config = YamlConfiguration.loadConfiguration(file.toFile());
            ConfigurationSection lockedSection = config.getConfigurationSection("locked");
            if (lockedSection != null) {
                for (String key : lockedSection.getKeys(false)) {
                    String value = lockedSection.getString(key);
                    if (value == null) {
                        continue;
                    }
                    try {
                        UUID owner = UUID.fromString(value);
                        String[] parts = key.split(":", 4);
                        if (parts.length != 4) {
                            throw new IllegalArgumentException("expected world:x:y:z");
                        }
                        UUID worldId = UUID.fromString(parts[0]);
                        int x = Integer.parseInt(parts[1]);
                        int y = Integer.parseInt(parts[2]);
                        int z = Integer.parseInt(parts[3]);
                        locked.computeIfAbsent(worldId, id -> new Long2ObjectOpenHashMap<>())
                                .put(Block.getBlockKey(x, y, z), owner);
                    } catch (IllegalArgumentException ex) {
                        plugin.getLogger().warning("Skipping invalid locked container entry '" + key + "'.");
                    }
                }
            }

            ConfigurationSection trustedSection = config.getConfigurationSection("trusted");
            if (trustedSection != null) {
                for (String key : trustedSection.getKeys(false)) {
                    try {
                        UUID owner = UUID.fromString(key);
                        Set<UUID> viewers = trusted.computeIfAbsent(owner, id -> new HashSet<>());
                        for (String entry : trustedSection.getStringList(key)) {
                            try {
                                viewers.add(UUID.fromString(entry));
                            } catch (IllegalArgumentException ignored) {
                                // Skip malformed trusted UUIDs.
                            }
                        }
                    } catch (IllegalArgumentException ex) {
                        plugin.getLogger().warning("Skipping invalid locker trust entry '" + key + "'.");
                    }
                }
            }
        } catch (Exception ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not load locker.yml", ex);
        }
    }

    public void shutdown() {
        lockerMode.clear();
        saver.flushSync();
    }

    private String serialize() {
        YamlConfiguration config = new YamlConfiguration();
        ConfigurationSection lockedSection = config.createSection("locked");
        for (Map.Entry<UUID, Long2ObjectMap<UUID>> worldEntry : locked.entrySet()) {
            String worldId = worldEntry.getKey().toString();
            for (Long2ObjectMap.Entry<UUID> entry : worldEntry.getValue().long2ObjectEntrySet()) {
                long key = entry.getLongKey();
                lockedSection.set(worldId + ":" + Block.getBlockKeyX(key) + ":" + Block.getBlockKeyY(key)
                        + ":" + Block.getBlockKeyZ(key), entry.getValue().toString());
            }
        }
        ConfigurationSection trustedSection = config.createSection("trusted");
        for (Map.Entry<UUID, Set<UUID>> entry : trusted.entrySet()) {
            List<String> ids = new ArrayList<>();
            for (UUID id : entry.getValue()) {
                ids.add(id.toString());
            }
            trustedSection.set(entry.getKey().toString(), ids);
        }
        return config.saveToString();
    }

    public boolean toggleLockerMode(Player player) {
        UUID uuid = player.getUniqueId();
        if (!lockerMode.remove(uuid)) {
            lockerMode.add(uuid);
            return true;
        }
        return false;
    }

    public boolean isInLockerMode(Player player) {
        return lockerMode.contains(player.getUniqueId());
    }

    public boolean addTrusted(UUID owner, UUID viewer) {
        if (owner.equals(viewer)) {
            return false;
        }
        boolean changed = trusted.computeIfAbsent(owner, id -> new HashSet<>()).add(viewer);
        if (changed) {
            saver.markDirty();
        }
        return changed;
    }

    public boolean removeTrusted(UUID owner, UUID viewer) {
        Set<UUID> viewers = trusted.get(owner);
        if (viewers == null || !viewers.remove(viewer)) {
            return false;
        }
        if (viewers.isEmpty()) {
            trusted.remove(owner);
        }
        saver.markDirty();
        return true;
    }

    public boolean isTrusted(UUID owner, UUID viewer) {
        Set<UUID> viewers = trusted.get(owner);
        return viewers != null && viewers.contains(viewer);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getHand() != null && event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        if (!isInLockerMode(player)) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || !MonitorManager.isChestLike(block.getType())) {
            return;
        }
        event.setCancelled(true);

        ToggleResult result = toggleLock(player, block);
        switch (result) {
            case LOCKED -> player.sendActionBar(
                    Component.text("Container locked.", NamedTextColor.GREEN));
            case UNLOCKED -> player.sendActionBar(
                    Component.text("Container unlocked.", NamedTextColor.GRAY));
            case NOT_OWNED -> player.sendActionBar(Component.text(
                    "You can only lock containers you placed yourself.", NamedTextColor.RED));
            case NOT_CONTAINER -> {
            }
        }
    }

    private ToggleResult toggleLock(Player player, Block clicked) {
        List<Block> blocks = containerBlocks(clicked);
        if (blocks.isEmpty()) {
            return ToggleResult.NOT_CONTAINER;
        }

        UUID owner = null;
        for (Block block : blocks) {
            UUID blockOwner = monitor.ownerAt(block);
            if (blockOwner != null) {
                if (owner != null && !owner.equals(blockOwner)) {
                    return ToggleResult.NOT_OWNED;
                }
                owner = blockOwner;
            }
        }
        if (owner == null || !owner.equals(player.getUniqueId())) {
            return ToggleResult.NOT_OWNED;
        }

        UUID lockOwner = null;
        for (Block block : blocks) {
            UUID existing = lockOwnerAt(block);
            if (existing != null) {
                lockOwner = existing;
                break;
            }
        }
        if (lockOwner != null) {
            if (!lockOwner.equals(player.getUniqueId())) {
                return ToggleResult.NOT_OWNED;
            }
            boolean changed = false;
            for (Block block : blocks) {
                changed |= removeLockSilently(block);
            }
            if (changed) {
                saver.markDirty();
            }
            return ToggleResult.UNLOCKED;
        }

        for (Block block : blocks) {
            locked.computeIfAbsent(block.getWorld().getUID(), id -> new Long2ObjectOpenHashMap<>())
                    .put(block.getBlockKey(), player.getUniqueId());
        }
        saver.markDirty();
        return ToggleResult.LOCKED;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        List<Block> blocks = monitor.containerBlocks(event.getInventory());
        if (blocks.isEmpty()) {
            return;
        }
        UUID owner = null;
        for (Block block : blocks) {
            UUID lockOwner = lockOwnerAt(block);
            if (lockOwner != null) {
                owner = lockOwner;
                break;
            }
        }
        if (owner == null) {
            return;
        }
        if (owner.equals(player.getUniqueId())) {
            return;
        }
        if (roles.hasPermission(player, ADMIN_PERMISSION)) {
            return;
        }
        if (isTrusted(owner, player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        player.sendMessage(Component.text("That container is locked by " + ownerName(owner) + ".",
                NamedTextColor.RED));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!MonitorManager.isChestLike(block.getType())) {
            return;
        }
        boolean changed = false;
        for (Block part : containerBlocks(block)) {
            changed |= removeLockSilently(part);
        }
        if (changed) {
            saver.markDirty();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lockerMode.remove(event.getPlayer().getUniqueId());
    }

    private List<Block> containerBlocks(Block clicked) {
        List<Block> blocks = new ArrayList<>();
        BlockState state = clicked.getState();
        if (state instanceof Container container) {
            Inventory inventory = container.getInventory();
            blocks.addAll(monitor.containerBlocks(inventory));
        }
        if (!blocks.contains(clicked)) {
            blocks.add(clicked);
        }
        return blocks;
    }

    private UUID lockOwnerAt(Block block) {
        Long2ObjectMap<UUID> worldLocked = locked.get(block.getWorld().getUID());
        return worldLocked == null ? null : worldLocked.get(block.getBlockKey());
    }

    private boolean removeLockSilently(Block block) {
        UUID worldId = block.getWorld().getUID();
        Long2ObjectMap<UUID> worldLocked = locked.get(worldId);
        if (worldLocked == null) {
            return false;
        }
        UUID removed = worldLocked.remove(block.getBlockKey());
        if (removed == null) {
            return false;
        }
        if (worldLocked.isEmpty()) {
            locked.remove(worldId);
        }
        return true;
    }

    private String ownerName(UUID uuid) {
        OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
        String name = offline.getName();
        return name != null ? name : "another player";
    }

    public enum ToggleResult {
        LOCKED,
        UNLOCKED,
        NOT_OWNED,
        NOT_CONTAINER
    }
}

package postworlddiary.c0ral.monitor;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.DoubleChest;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.storage.DebouncedFileSaver;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Watches chests placed by players and alerts staff when someone else takes items from them.
 * Owner storage uses packed block keys and debounced async writes so block placement never
 * touches disk on the main thread.
 */
public final class MonitorManager implements Listener {

    private static final Set<Material> CHEST_LIKE = EnumSet.noneOf(Material.class);

    static {
        for (Material material : Material.values()) {
            String name = material.name();
            if (material == Material.CHEST || material == Material.TRAPPED_CHEST || material == Material.BARREL
                    || name.equals("COPPER_CHEST")
                    || name.endsWith("_COPPER_CHEST")
                    || name.endsWith("SHULKER_BOX")) {
                CHEST_LIKE.add(material);
            }
        }
    }

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final Path ownersFile;
    private final Map<UUID, Long2ObjectMap<UUID>> owners = new HashMap<>();
    private final DebouncedFileSaver ownersSaver;
    private final Map<UUID, ContainerWatch> watches = new HashMap<>();
    private boolean enabled;

    public static boolean isChestLike(Material material) {
        return CHEST_LIKE.contains(material);
    }

    public MonitorManager(C0ralPlugin plugin, RoleManager roles) {
        this.plugin = plugin;
        this.roles = roles;
        this.ownersFile = plugin.getDataFolder().toPath().resolve("chest-owners.yml");
        this.ownersSaver = new DebouncedFileSaver(
                plugin, ownersFile, "chest-owners.yml", this::serializeOwners);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean toggle(CommandSender actor) {
        enabled = !enabled;
        if (!enabled) {
            watches.clear();
        }
        plugin.getLogger().info("Chest monitoring " + (enabled ? "enabled" : "disabled")
                + " by " + actor.getName());
        return enabled;
    }

    public void load() {
        owners.clear();
        if (!Files.exists(ownersFile)) {
            return;
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(ownersFile.toFile());
        for (String key : config.getKeys(false)) {
            String value = config.getString(key);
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
                owners.computeIfAbsent(worldId, id -> new Long2ObjectOpenHashMap<>())
                        .put(Block.getBlockKey(x, y, z), owner);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping invalid chest owner entry '" + key + "'.");
            }
        }
    }

    private String serializeOwners() {
        YamlConfiguration config = new YamlConfiguration();
        for (Map.Entry<UUID, Long2ObjectMap<UUID>> worldEntry : owners.entrySet()) {
            String worldId = worldEntry.getKey().toString();
            Long2ObjectMap<UUID> worldOwners = worldEntry.getValue();
            for (Long2ObjectMap.Entry<UUID> entry : worldOwners.long2ObjectEntrySet()) {
                long key = entry.getLongKey();
                config.set(worldId + ":" + Block.getBlockKeyX(key) + ":" + Block.getBlockKeyY(key)
                        + ":" + Block.getBlockKeyZ(key), entry.getValue().toString());
            }
        }
        return config.saveToString();
    }

    public void shutdown() {
        watches.clear();
        ownersSaver.flushSync();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (!CHEST_LIKE.contains(block.getType())) {
            return;
        }
        owners.computeIfAbsent(block.getWorld().getUID(), id -> new Long2ObjectOpenHashMap<>())
                .put(block.getBlockKey(), event.getPlayer().getUniqueId());
        ownersSaver.markDirty();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!CHEST_LIKE.contains(block.getType())) {
            return;
        }
        UUID worldId = block.getWorld().getUID();
        Long2ObjectMap<UUID> worldOwners = owners.get(worldId);
        if (worldOwners == null) {
            return;
        }
        if (worldOwners.remove(block.getBlockKey()) != null) {
            if (worldOwners.isEmpty()) {
                owners.remove(worldId);
            }
            ownersSaver.markDirty();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!enabled || !(event.getPlayer() instanceof Player player)) {
            return;
        }

        Inventory inventory = event.getInventory();
        List<Block> blocks = containerBlocks(inventory);
        if (blocks.isEmpty()) {
            return;
        }

        Set<UUID> chestOwners = new HashSet<>();
        for (Block block : blocks) {
            UUID owner = ownerAt(block);
            if (owner != null) {
                chestOwners.add(owner);
            }
        }
        if (chestOwners.isEmpty() || chestOwners.contains(player.getUniqueId())) {
            return;
        }

        Block first = blocks.get(0);
        watches.put(player.getUniqueId(), new ContainerWatch(
                inventory,
                first.getWorld(),
                first.getX(),
                first.getY(),
                first.getZ(),
                chestOwners.iterator().next(),
                countItems(inventory.getContents())));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        scheduleWatchCheck(event.getWhoClicked());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        scheduleWatchCheck(event.getWhoClicked());
    }

    private void scheduleWatchCheck(Object whoClicked) {
        if (!enabled || !(whoClicked instanceof Player player)) {
            return;
        }
        ContainerWatch watch = watches.get(player.getUniqueId());
        if (watch == null || watch.alerted || watch.checkScheduled) {
            return;
        }
        watch.checkScheduled = true;
        Bukkit.getScheduler().runTask(plugin, () -> {
            watch.checkScheduled = false;
            if (watches.get(player.getUniqueId()) == watch) {
                checkWatch(player, watch);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        ContainerWatch watch = watches.remove(player.getUniqueId());
        if (watch != null) {
            checkWatch(player, watch);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        watches.remove(event.getPlayer().getUniqueId());
    }

    private void checkWatch(Player player, ContainerWatch watch) {
        if (!enabled || watch.alerted) {
            return;
        }

        List<ItemStack> taken = new ArrayList<>();
        Map<Material, List<ItemAmount>> current = countItems(watch.inventory.getContents());
        for (Map.Entry<Material, List<ItemAmount>> typeEntry : watch.snapshot.entrySet()) {
            List<ItemAmount> currentBucket = current.get(typeEntry.getKey());
            for (ItemAmount before : typeEntry.getValue()) {
                int now = 0;
                if (currentBucket != null) {
                    for (ItemAmount after : currentBucket) {
                        if (before.stack.isSimilar(after.stack)) {
                            now += after.amount;
                        }
                    }
                }
                int removed = before.amount - now;
                if (removed > 0) {
                    ItemStack stack = before.stack.clone();
                    stack.setAmount(removed);
                    taken.add(stack);
                }
            }
        }
        if (taken.isEmpty()) {
            return;
        }

        watch.alerted = true;
        notifyStaff(player, watch, taken);
    }

    private void notifyStaff(Player thief, ContainerWatch watch, List<ItemStack> taken) {
        Component items = Component.empty();
        for (int i = 0; i < taken.size(); i++) {
            if (i > 0) {
                items = items.append(Component.text(", ", NamedTextColor.GRAY));
            }
            items = items.append(formatItem(taken.get(i)));
        }

        String ownerName = ownerName(watch.owner);
        String where = watch.x + ", " + watch.y + ", " + watch.z + " in " + watch.world.getName();

        Component message = Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(" monitor: ", NamedTextColor.GOLD))
                .append(Component.text(thief.getName(), NamedTextColor.YELLOW))
                .append(Component.text(" took ", NamedTextColor.GRAY))
                .append(items)
                .append(Component.text(" from ", NamedTextColor.GRAY))
                .append(Component.text(ownerName + "'s chest", NamedTextColor.YELLOW))
                .append(Component.text(" at " + where, NamedTextColor.GRAY));

        for (Player online : Bukkit.getOnlinePlayers()) {
            if (roles.hasPermission(online, "c0ral.admin.alerts")) {
                online.sendMessage(message);
                online.playSound(
                        online.getLocation(),
                        Sound.ENTITY_EXPERIENCE_ORB_PICKUP,
                        SoundCategory.MASTER,
                        1.0f,
                        1.2f);
            }
        }
        Bukkit.getConsoleSender().sendMessage(message);
    }

    private String ownerName(UUID uuid) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            return online.getName();
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
        String name = offline.getName();
        return name != null ? name : "unknown";
    }

    private Component formatItem(ItemStack stack) {
        String name = stack.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        name = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        return Component.text(stack.getAmount() + "x " + name, NamedTextColor.WHITE);
    }

    public List<Block> containerBlocks(Inventory inventory) {
        List<Block> blocks = new ArrayList<>();
        InventoryHolder holder = inventory.getHolder();
        if (holder instanceof DoubleChest doubleChest) {
            addHolderBlock(doubleChest.getLeftSide(), blocks);
            addHolderBlock(doubleChest.getRightSide(), blocks);
        } else {
            addHolderBlock(holder, blocks);
        }
        return blocks;
    }

    private void addHolderBlock(InventoryHolder holder, List<Block> blocks) {
        if (holder instanceof BlockInventoryHolder blockHolder) {
            Block block = blockHolder.getBlock();
            if (CHEST_LIKE.contains(block.getType()) && !blocks.contains(block)) {
                blocks.add(block);
            }
        }
    }

    public UUID ownerAt(Block block) {
        Long2ObjectMap<UUID> worldOwners = owners.get(block.getWorld().getUID());
        return worldOwners == null ? null : worldOwners.get(block.getBlockKey());
    }

    private Map<Material, List<ItemAmount>> countItems(ItemStack[] contents) {
        Map<Material, List<ItemAmount>> counts = new EnumMap<>(Material.class);
        for (ItemStack stack : contents) {
            if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
                continue;
            }
            List<ItemAmount> bucket = counts.computeIfAbsent(stack.getType(), type -> new ArrayList<>(2));
            boolean found = false;
            for (ItemAmount amount : bucket) {
                if (amount.stack.isSimilar(stack)) {
                    amount.amount += stack.getAmount();
                    found = true;
                    break;
                }
            }
            if (!found) {
                ItemStack key = stack.clone();
                key.setAmount(1);
                bucket.add(new ItemAmount(key, stack.getAmount()));
            }
        }
        return counts;
    }

    private static final class ItemAmount {
        private final ItemStack stack;
        private int amount;

        private ItemAmount(ItemStack stack, int amount) {
            this.stack = stack;
            this.amount = amount;
        }
    }

    private static final class ContainerWatch {
        private final Inventory inventory;
        private final World world;
        private final int x;
        private final int y;
        private final int z;
        private final UUID owner;
        private final Map<Material, List<ItemAmount>> snapshot;
        private boolean alerted;
        private boolean checkScheduled;

        private ContainerWatch(Inventory inventory, World world, int x, int y, int z, UUID owner,
                               Map<Material, List<ItemAmount>> snapshot) {
            this.inventory = inventory;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.owner = owner;
            this.snapshot = snapshot;
        }
    }
}

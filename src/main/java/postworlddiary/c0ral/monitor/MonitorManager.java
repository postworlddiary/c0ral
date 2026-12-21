package postworlddiary.c0ral.monitor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Watches chests placed by players and alerts staff when someone else takes items from them.
 */
public final class MonitorManager implements Listener {

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final Path ownersFile;
    private final Map<String, UUID> owners = new HashMap<>();
    private final Map<UUID, ContainerWatch> watches = new HashMap<>();
    private boolean enabled;

    public MonitorManager(C0ralPlugin plugin, RoleManager roles) {
        this.plugin = plugin;
        this.roles = roles;
        this.ownersFile = plugin.getDataFolder().toPath().resolve("chest-owners.yml");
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
                owners.put(key, UUID.fromString(value));
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping invalid chest owner entry '" + key + "'.");
            }
        }
    }

    public void save() {
        YamlConfiguration config = new YamlConfiguration();
        owners.forEach((key, uuid) -> config.set(key, uuid.toString()));
        try {
            Files.createDirectories(ownersFile.getParent());
            config.save(ownersFile.toFile());
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save chest-owners.yml", ex);
        }
    }

    public void shutdown() {
        watches.clear();
        save();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (!isChestLike(block.getType())) {
            return;
        }
        owners.put(blockKey(block), event.getPlayer().getUniqueId());
        save();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!isChestLike(block.getType())) {
            return;
        }
        if (owners.remove(blockKey(block)) != null) {
            save();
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
            UUID owner = owners.get(blockKey(block));
            if (owner != null) {
                chestOwners.add(owner);
            }
        }
        if (chestOwners.isEmpty() || chestOwners.contains(player.getUniqueId())) {
            return;
        }

        UUID owner = chestOwners.iterator().next();
        watches.put(player.getUniqueId(), new ContainerWatch(
                inventory,
                blocks.get(0).getLocation(),
                owner,
                countItems(inventory.getContents())));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!enabled || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ContainerWatch watch = watches.get(player.getUniqueId());
        if (watch == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> checkWatch(player, watch));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!enabled || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ContainerWatch watch = watches.get(player.getUniqueId());
        if (watch == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> checkWatch(player, watch));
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

        List<ItemAmount> current = countItems(watch.inventory.getContents());
        List<ItemStack> taken = new ArrayList<>();
        for (ItemAmount before : watch.snapshot) {
            int now = 0;
            for (ItemAmount after : current) {
                if (before.stack.isSimilar(after.stack)) {
                    now += after.amount;
                }
            }
            int removed = before.amount - now;
            if (removed > 0) {
                ItemStack stack = before.stack.clone();
                stack.setAmount(removed);
                taken.add(stack);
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

        Location location = watch.location;
        String ownerName = ownerName(watch.owner);
        String where = location.getBlockX() + ", " + location.getBlockY() + ", "
                + location.getBlockZ() + " in " + location.getWorld().getName();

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

    private List<Block> containerBlocks(Inventory inventory) {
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
            if (isChestLike(block.getType()) && !blocks.contains(block)) {
                blocks.add(block);
            }
        }
    }

    private boolean isChestLike(Material material) {
        if (material == Material.CHEST || material == Material.TRAPPED_CHEST
                || material == Material.BARREL) {
            return true;
        }
        String name = material.name();
        return name.equals("COPPER_CHEST")
                || name.endsWith("_COPPER_CHEST")
                || name.endsWith("SHULKER_BOX");
    }

    private String blockKey(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private List<ItemAmount> countItems(ItemStack[] contents) {
        List<ItemAmount> counts = new ArrayList<>();
        for (ItemStack stack : contents) {
            if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
                continue;
            }
            boolean found = false;
            for (ItemAmount amount : counts) {
                if (amount.stack.isSimilar(stack)) {
                    amount.amount += stack.getAmount();
                    found = true;
                    break;
                }
            }
            if (!found) {
                ItemStack key = stack.clone();
                key.setAmount(1);
                counts.add(new ItemAmount(key, stack.getAmount()));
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
        private final Location location;
        private final UUID owner;
        private final List<ItemAmount> snapshot;
        private boolean alerted;

        private ContainerWatch(Inventory inventory, Location location, UUID owner,
                               List<ItemAmount> snapshot) {
            this.inventory = inventory;
            this.location = location;
            this.owner = owner;
            this.snapshot = snapshot;
        }
    }
}

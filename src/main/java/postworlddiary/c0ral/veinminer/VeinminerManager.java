package postworlddiary.c0ral.veinminer;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import postworlddiary.c0ral.C0ralPlugin;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Optional veinminer: breaking a log or ore breaks connected blocks of the same type, up to the
 * configured limit. Off by default and enabled server-wide with veinminer.enabled or /c0ral setup.
 */
public final class VeinminerManager implements Listener {

    private static final BlockFace[] FACES = {
            BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH,
            BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST
    };

    private final C0ralPlugin plugin;

    public VeinminerManager(C0ralPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!plugin.getConfig().getBoolean("veinminer.enabled", false)) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.isSneaking()) {
            return;
        }
        if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }

        Block origin = event.getBlock();
        Material type = origin.getType();
        if (!isVeinBlock(type)) {
            return;
        }

        int maxBlocks = Math.max(1, Math.min(256,
                plugin.getConfig().getInt("veinminer.max-blocks", 64)));
        int limit = maxBlocks - 1;
        if (limit <= 0) {
            return;
        }

        List<Block> connected = findConnected(origin, type, limit);
        if (connected.isEmpty()) {
            return;
        }

        // The origin block gets its normal durability hit from vanilla. Each extra veinmined
        // block takes one more durability hit, applied after vanilla finishes the origin break
        // so the hand stack and its enchantments are never replaced mid-break.
        ItemStack toolSnapshot = player.getInventory().getItemInMainHand().clone();
        int brokenExtras = 0;
        for (Block block : connected) {
            if (block.getType() != type) {
                continue;
            }
            block.breakNaturally(toolSnapshot.clone());
            brokenExtras++;
        }
        if (brokenExtras > 0) {
            UUID owner = player.getUniqueId();
            Material toolType = toolSnapshot.getType();
            int hits = brokenExtras;
            Bukkit.getScheduler().runTask(plugin, () -> applyVeinDamage(owner, toolType, hits));
        }
    }

    private void applyVeinDamage(UUID owner, Material toolType, int hits) {
        Player player = Bukkit.getPlayer(owner);
        if (player == null || !player.isOnline()) {
            return;
        }
        if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        for (int i = 0; i < hits; i++) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand.isEmpty() || hand.getType() != toolType || hand.getType().getMaxDurability() <= 0) {
                return;
            }
            player.damageItemStack(EquipmentSlot.HAND, 1);
        }
    }

    private static boolean isVeinBlock(Material material) {
        String name = material.name();
        return name.endsWith("_LOG")
                || name.endsWith("_STEM")
                || name.endsWith("_ORE")
                || material == Material.ANCIENT_DEBRIS;
    }

    private static List<Block> findConnected(Block origin, Material type, int limit) {
        List<Block> result = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        Deque<Block> queue = new ArrayDeque<>();
        visited.add(Block.getBlockKey(origin.getX(), origin.getY(), origin.getZ()));
        queue.add(origin);

        while (!queue.isEmpty() && result.size() < limit) {
            Block current = queue.poll();
            for (BlockFace face : FACES) {
                Block neighbor = current.getRelative(face);
                long key = Block.getBlockKey(neighbor.getX(), neighbor.getY(), neighbor.getZ());
                if (!visited.add(key) || neighbor.getType() != type) {
                    continue;
                }
                result.add(neighbor);
                if (result.size() >= limit) {
                    break;
                }
                queue.add(neighbor);
            }
        }
        return result;
    }
}

package postworlddiary.c0ral.veinminer;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import postworlddiary.c0ral.C0ralPlugin;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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

        // Durability for the origin block is applied by vanilla. Each extra veinmined block
        // consumes the same tool durability and drop behavior as if it were mined by hand.
        ItemStack tool = player.getInventory().getItemInMainHand().clone();
        for (Block block : connected) {
            if (block.getType() != type) {
                continue;
            }
            if (tool != null && !tool.isEmpty() && tool.getType().getMaxDurability() > 0) {
                ItemStack damaged = tool.damage(1, player);
                if (damaged == null || damaged.isEmpty()) {
                    player.getInventory().setItemInMainHand(ItemStack.empty());
                    block.breakNaturally(tool);
                    break;
                }
                tool = damaged;
                player.getInventory().setItemInMainHand(tool);
            }
            block.breakNaturally(tool);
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

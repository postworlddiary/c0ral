package postworlddiary.c0ral.admin;

import postworlddiary.c0ral.roles.RoleManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AdminToolbox-style moderation tools: spectate/admin mode with a temporary inventory,
 * reveal, fullbright, freeze, and yell.
 */
public final class AdminManager implements Listener {

    private final RoleManager roles;
    private final Map<UUID, AdminSession> sessions = new HashMap<>();
    private final Map<UUID, FreezeState> frozen = new HashMap<>();

    public AdminManager(RoleManager roles) {
        this.roles = roles;
    }

    public boolean isAdmin(Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    public boolean isFrozen(Player player) {
        return frozen.containsKey(player.getUniqueId());
    }

    public void toggleAdmin(Player player) {
        if (isAdmin(player)) {
            exitAdmin(player);
        } else {
            enterAt(player, player.getLocation(), "their current location");
        }
    }

    public void enterAt(Player player, Location target, String description) {
        AdminSession session = sessions.get(player.getUniqueId());
        boolean entering = session == null;

        if (entering) {
            session = new AdminSession(player);
            sessions.put(player.getUniqueId(), session);

            player.setGameMode(GameMode.SPECTATOR);
            player.setInvulnerable(true);

            PlayerInventory inventory = player.getInventory();
            inventory.clear();
            inventory.setArmorContents(new ItemStack[4]);
            inventory.setItemInOffHand(null);
            player.updateInventory();

            player.sendMessage(Component.text("Admin mode enabled.", NamedTextColor.GREEN));
            notifyStaff(Component.text("[Admin] ", NamedTextColor.GRAY)
                    .append(Component.text(player.getName(), NamedTextColor.WHITE))
                    .append(Component.text(" entered admin mode.", NamedTextColor.GRAY)));
        }

        session.moveTo(target);
        player.sendMessage(Component.text("Teleported to " + description + ".", NamedTextColor.GRAY));
        notifyStaff(Component.text("[Admin] ", NamedTextColor.GRAY)
                .append(Component.text(player.getName(), NamedTextColor.WHITE))
                .append(Component.text(" targeted " + description + ".", NamedTextColor.GRAY)));
    }

    public void exitAdmin(Player player) {
        exitAdmin(player, true);
    }

    private void exitAdmin(Player player, boolean announce) {
        AdminSession session = sessions.remove(player.getUniqueId());
        if (session == null) {
            return;
        }

        PlayerInventory inventory = player.getInventory();
        inventory.clear();
        inventory.setContents(session.contents);
        inventory.setArmorContents(session.armor);
        inventory.setItemInOffHand(session.offhand);

        player.setInvulnerable(session.previousInvulnerable);
        player.setWalkSpeed(session.previousWalkSpeed);
        player.setFlySpeed(session.previousFlySpeed);
        player.setAllowFlight(session.previousAllowFlight);
        if (session.previousAllowFlight) {
            player.setFlying(session.previousFlying);
        }

        if (session.fullbright && !session.hadNightVision) {
            player.removePotionEffect(PotionEffectType.NIGHT_VISION);
        }

        player.teleport(session.origin);
        player.setGameMode(session.previousGameMode);
        player.updateInventory();

        if (announce) {
            player.sendMessage(Component.text("Admin mode disabled.", NamedTextColor.GREEN));
            notifyStaff(Component.text("[Admin] ", NamedTextColor.GRAY)
                    .append(Component.text(player.getName(), NamedTextColor.WHITE))
                    .append(Component.text(" left admin mode.", NamedTextColor.GRAY)));
        }
    }

    public boolean back(Player player) {
        AdminSession session = sessions.get(player.getUniqueId());
        if (session == null || session.historyIndex <= 0) {
            return false;
        }
        session.historyIndex--;
        player.teleport(session.history.get(session.historyIndex));
        return true;
    }

    public boolean forward(Player player) {
        AdminSession session = sessions.get(player.getUniqueId());
        if (session == null || session.historyIndex >= session.history.size() - 1) {
            return false;
        }
        session.historyIndex++;
        player.teleport(session.history.get(session.historyIndex));
        return true;
    }

    public boolean reveal(Player player) {
        AdminSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            return false;
        }

        session.revealed = true;
        player.setGameMode(GameMode.SURVIVAL);
        player.setInvulnerable(true);
        player.setAllowFlight(false);
        player.setFlying(false);
        player.sendMessage(Component.text("You are now revealed.", NamedTextColor.GREEN));
        notifyStaff(Component.text("[Admin] ", NamedTextColor.GRAY)
                .append(Component.text(player.getName(), NamedTextColor.WHITE))
                .append(Component.text(" revealed themselves at their current location.", NamedTextColor.GRAY)));
        return true;
    }

    public boolean toggleFullbright(Player player) {
        AdminSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            return false;
        }

        session.fullbright = !session.fullbright;
        if (session.fullbright) {
            player.addPotionEffect(new PotionEffect(
                    PotionEffectType.NIGHT_VISION,
                    PotionEffect.INFINITE_DURATION,
                    0,
                    false,
                    false,
                    false));
        } else if (!session.hadNightVision) {
            player.removePotionEffect(PotionEffectType.NIGHT_VISION);
        }
        return true;
    }

    public boolean hasFullbright(Player player) {
        AdminSession session = sessions.get(player.getUniqueId());
        return session != null && session.fullbright;
    }

    public boolean freeze(Player target) {
        UUID uuid = target.getUniqueId();
        if (frozen.containsKey(uuid)) {
            return false;
        }

        frozen.put(uuid, new FreezeState(
                target.getWalkSpeed(),
                target.getFlySpeed(),
                target.getAllowFlight(),
                target.isFlying()));
        target.setWalkSpeed(0f);
        target.setFlySpeed(0f);
        target.setFlying(false);
        target.setAllowFlight(false);
        target.setSprinting(false);
        target.sendMessage(Component.text("You have been frozen.", NamedTextColor.RED));
        return true;
    }

    public boolean unfreeze(Player target) {
        FreezeState state = frozen.remove(target.getUniqueId());
        if (state == null) {
            return false;
        }

        target.setWalkSpeed(state.walkSpeed);
        target.setFlySpeed(state.flySpeed);
        target.setAllowFlight(state.allowFlight);
        if (state.allowFlight) {
            target.setFlying(state.flying);
        }
        target.sendMessage(Component.text("You have been unfrozen.", NamedTextColor.GREEN));
        return true;
    }

    public void yell(Player target, String message) {
        String[] parts = message.split("\\|", 2);
        Component title = legacy(parts[0].trim());
        Component subtitle = parts.length > 1 ? legacy(parts[1].trim()) : Component.empty();

        target.showTitle(Title.title(
                title,
                subtitle,
                Title.Times.times(
                        Duration.ofMillis(500),
                        Duration.ofSeconds(3),
                        Duration.ofMillis(500))));
    }

    public void notifyStaff(Component message) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (roles.hasPermission(online, "c0ral.admin.alerts")) {
                online.sendMessage(message);
            }
        }
        Bukkit.getConsoleSender().sendMessage(message);
    }

    public void shutdown() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            exitAdmin(online, false);
            unfreeze(online);
        }
        sessions.clear();
        frozen.clear();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMove(PlayerMoveEvent event) {
        if (frozen.isEmpty()) {
            return;
        }
        Player player = event.getPlayer();
        if (!isFrozen(player)) {
            return;
        }

        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        if (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ()) {
            return;
        }

        Location blocked = to.clone();
        blocked.setX(from.getX());
        blocked.setZ(from.getZ());
        if (blocked.getY() > from.getY()) {
            blocked.setY(from.getY());
        }
        event.setTo(blocked);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (sessions.isEmpty() && frozen.isEmpty()) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        if (isAdmin(player) || isFrozen(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (frozen.isEmpty()) {
            return;
        }
        if (event.getDamager() instanceof Player damager && isFrozen(damager)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (sessions.isEmpty() && frozen.isEmpty()) {
            return;
        }
        if (event.getTarget() instanceof Player player
                && (isAdmin(player) || isFrozen(player))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (frozen.isEmpty()) {
            return;
        }
        if (isFrozen(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (frozen.isEmpty()) {
            return;
        }
        if (isFrozen(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        exitAdmin(event.getPlayer(), false);
        unfreeze(event.getPlayer());
    }

    private Component legacy(String input) {
        return LegacyComponentSerializer.legacyAmpersand()
                .deserialize(input)
                .colorIfAbsent(NamedTextColor.RED);
    }

    private static ItemStack[] cloneContents(ItemStack[] contents) {
        ItemStack[] copy = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            copy[i] = contents[i] == null ? null : contents[i].clone();
        }
        return copy;
    }

    private static final class AdminSession {
        private final Player player;
        private final Location origin;
        private final GameMode previousGameMode;
        private final ItemStack[] contents;
        private final ItemStack[] armor;
        private final ItemStack offhand;
        private final boolean previousInvulnerable;
        private final float previousWalkSpeed;
        private final float previousFlySpeed;
        private final boolean previousAllowFlight;
        private final boolean previousFlying;
        private final boolean hadNightVision;
        private final List<Location> history = new ArrayList<>();
        private int historyIndex;
        private boolean fullbright;
        private boolean revealed;

        private AdminSession(Player player) {
            this.player = player;
            this.origin = player.getLocation().clone();
            this.previousGameMode = player.getGameMode();
            this.contents = cloneContents(player.getInventory().getContents());
            this.armor = cloneContents(player.getInventory().getArmorContents());
            this.offhand = player.getInventory().getItemInOffHand().clone();
            this.previousInvulnerable = player.isInvulnerable();
            this.previousWalkSpeed = player.getWalkSpeed();
            this.previousFlySpeed = player.getFlySpeed();
            this.previousAllowFlight = player.getAllowFlight();
            this.previousFlying = player.isFlying();
            this.hadNightVision = player.hasPotionEffect(PotionEffectType.NIGHT_VISION);
            this.history.add(origin);
            this.historyIndex = 0;
        }

        private void moveTo(Location target) {
            if (historyIndex < history.size() - 1) {
                history.subList(historyIndex + 1, history.size()).clear();
            }
            history.add(target.clone());
            historyIndex = history.size() - 1;
            player.teleport(target);
        }
    }

    private record FreezeState(float walkSpeed, float flySpeed, boolean allowFlight, boolean flying) {
    }
}

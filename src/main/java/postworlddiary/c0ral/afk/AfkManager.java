package postworlddiary.c0ral.afk;

import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.text.LegacyText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Essentials-style /afk: marks the tab list, clears on chat or movement, blocks all damage while
 * AFK, auto-marks inactive players after a configurable delay, and counts down manual toggles.
 */
public final class AfkManager implements Listener {

    private static final long DEFAULT_AUTO_MINUTES = 5L;
    private static final long DEFAULT_COUNTDOWN_SECONDS = 5L;
    private static final long DISPLAY_INTERVAL_MILLIS = 5L * 60_000L;
    private static final long DISPLAY_INTERVAL_TICKS = DISPLAY_INTERVAL_MILLIS / 50L;

    private final C0ralPlugin plugin;
    private final NicknameManager nicknames;
    private final RoleManager roles;
    private final Set<UUID> afkPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> afkSince = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastActivity = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> pendingCountdowns = new ConcurrentHashMap<>();
    private final Map<UUID, String> pendingReasons = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> previousCollidable = new ConcurrentHashMap<>();

    private volatile long autoAfkMillis = DEFAULT_AUTO_MINUTES * 60_000L;
    private volatile long countdownSeconds = DEFAULT_COUNTDOWN_SECONDS;
    private BukkitTask autoTask;
    private BukkitTask displayTask;

    public AfkManager(C0ralPlugin plugin, NicknameManager nicknames, RoleManager roles) {
        this.plugin = plugin;
        this.nicknames = nicknames;
        this.roles = roles;
    }

    public void start() {
        autoAfkMillis = Math.max(1L, plugin.getConfig().getLong("afk.auto-minutes", DEFAULT_AUTO_MINUTES))
                * 60_000L;
        countdownSeconds = Math.max(0L, plugin.getConfig().getLong(
                "afk.countdown-seconds", DEFAULT_COUNTDOWN_SECONDS));

        long now = System.currentTimeMillis();
        for (Player online : Bukkit.getOnlinePlayers()) {
            lastActivity.put(online.getUniqueId(), now);
        }

        if (autoTask != null) {
            autoTask.cancel();
        }
        autoTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAutoAfk, 100L, 100L);
        if (displayTask != null) {
            displayTask.cancel();
        }
        displayTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAfkDisplays,
                DISPLAY_INTERVAL_TICKS, DISPLAY_INTERVAL_TICKS);
    }

    public void stop() {
        if (autoTask != null) {
            autoTask.cancel();
            autoTask = null;
        }
        if (displayTask != null) {
            displayTask.cancel();
            displayTask = null;
        }
        for (BukkitTask task : pendingCountdowns.values()) {
            task.cancel();
        }
        pendingCountdowns.clear();
        pendingReasons.clear();
        for (Player online : Bukkit.getOnlinePlayers()) {
            restoreCollidable(online);
        }
        previousCollidable.clear();
    }

    public boolean isAfk(Player player) {
        return afkPlayers.contains(player.getUniqueId());
    }

    public long autoAfkMinutes() {
        return Math.max(1L, autoAfkMillis / 60_000L);
    }

    public void toggle(Player player, String reason) {
        UUID uuid = player.getUniqueId();
        if (isAfk(player)) {
            setAfk(player, false, null, true);
            return;
        }
        if (pendingCountdowns.containsKey(uuid)) {
            cancelCountdown(player, true);
            return;
        }
        if (countdownSeconds <= 0L) {
            setAfk(player, true, reason, true);
            return;
        }
        startCountdown(player, reason);
    }

    private void startCountdown(Player player, String reason) {
        UUID uuid = player.getUniqueId();
        pendingReasons.put(uuid, reason == null ? "" : reason);

        AtomicInteger remaining = new AtomicInteger((int) countdownSeconds);
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline()) {
                cancelCountdown(player, false);
                return;
            }
            if (!pendingCountdowns.containsKey(uuid)) {
                holder[0].cancel();
                return;
            }
            int left = remaining.get();
            if (left <= 0) {
                holder[0].cancel();
                pendingCountdowns.remove(uuid);
                String stored = pendingReasons.remove(uuid);
                String resolved = stored == null || stored.isBlank() ? null : stored;
                setAfk(player, true, resolved, true);
                return;
            }
            player.sendActionBar(Component.text("Going AFK in " + left + "s...", NamedTextColor.GRAY));
            remaining.decrementAndGet();
        }, 0L, 20L);
        pendingCountdowns.put(uuid, holder[0]);
    }

    private void cancelCountdown(Player player, boolean notify) {
        UUID uuid = player.getUniqueId();
        pendingReasons.remove(uuid);
        BukkitTask task = pendingCountdowns.remove(uuid);
        if (task != null) {
            task.cancel();
            if (notify && player.isOnline()) {
                player.sendActionBar(Component.text("AFK cancelled.", NamedTextColor.GRAY));
            }
        }
    }

    public void setAfk(Player player, boolean afk, String reason, boolean announce) {
        UUID uuid = player.getUniqueId();

        if (afk) {
            cancelCountdown(player, false);
            if (!afkPlayers.add(uuid)) {
                return;
            }
            afkSince.put(uuid, System.currentTimeMillis());
            enterAfkState(player);
            refresh(player);
            player.sendMessage(Component.text("You are now AFK.", NamedTextColor.WHITE));
            if (announce) {
                Component message = Component.text("* ", NamedTextColor.GRAY)
                        .append(LegacyText.parse(nicknames.getDisplayName(player))
                                .colorIfAbsent(NamedTextColor.WHITE))
                        .append(Component.text(" is now AFK.", NamedTextColor.WHITE));
                if (reason != null && !reason.isBlank()) {
                    message = message.append(Component.text(" (" + reason + ")", NamedTextColor.GRAY));
                }
                broadcastExcept(player, message);
            }
        } else {
            if (!afkPlayers.remove(uuid)) {
                return;
            }
            afkSince.remove(uuid);
            restoreCollidable(player);
            refresh(player);
            player.sendMessage(Component.text("You are no longer AFK.", NamedTextColor.WHITE));
            if (announce) {
                broadcastExcept(player, Component.text("* ", NamedTextColor.GRAY)
                        .append(LegacyText.parse(nicknames.getDisplayName(player))
                                .colorIfAbsent(NamedTextColor.WHITE))
                        .append(Component.text(" is no longer AFK.", NamedTextColor.WHITE)));
            }
        }
    }

    /**
     * Clears AFK when the player returns to activity, using the same player and broadcast
     * messages as a manual /afk toggle.
     */
    public void autoClear(Player player) {
        setAfk(player, false, null, true);
    }

    public void resetActivity(Player player) {
        lastActivity.put(player.getUniqueId(), System.currentTimeMillis());
    }

    public void remove(Player player) {
        UUID uuid = player.getUniqueId();
        afkPlayers.remove(uuid);
        afkSince.remove(uuid);
        restoreCollidable(player);
        lastActivity.remove(uuid);
        pendingReasons.remove(uuid);
        BukkitTask task = pendingCountdowns.remove(uuid);
        if (task != null) {
            task.cancel();
        }
    }

    private void enterAfkState(Player player) {
        UUID uuid = player.getUniqueId();
        previousCollidable.putIfAbsent(uuid, player.isCollidable());
        player.setCollidable(false);
        player.setVelocity(new Vector(0, 0, 0));
        for (Entity nearby : player.getNearbyEntities(64, 64, 64)) {
            if (nearby instanceof Mob mob && player.equals(mob.getTarget())) {
                mob.setTarget(null);
            }
        }
    }

    private void restoreCollidable(Player player) {
        Boolean previous = previousCollidable.remove(player.getUniqueId());
        if (previous != null && player.isOnline()) {
            player.setCollidable(previous);
        }
    }

    public void refresh(Player player) {
        String label = null;
        if (isAfk(player)) {
            long since = afkSince.getOrDefault(player.getUniqueId(), System.currentTimeMillis());
            label = afkLabel(System.currentTimeMillis() - since);
        }
        nicknames.refreshTabListName(player, label);
    }

    /**
     * Builds the tab list AFK label. The display refreshes every 5 minutes, so the label stays
     * at a plain [AFK] for the first 5 minutes and then shows whole 5 minute steps.
     */
    private static String afkLabel(long elapsedMillis) {
        long steps = Math.max(0L, elapsedMillis / DISPLAY_INTERVAL_MILLIS);
        if (steps == 0L) {
            return "[AFK]";
        }
        return "[AFK " + formatDuration(steps * DISPLAY_INTERVAL_MILLIS) + "]";
    }

    private void refreshAfkDisplays() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (afkPlayers.contains(online.getUniqueId())) {
                refresh(online);
            }
        }
    }

    private static String formatDuration(long millis) {
        long totalSeconds = Math.max(0L, millis / 1000L);
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        StringBuilder out = new StringBuilder();
        if (hours > 0L) {
            out.append(hours).append('h');
        }
        if (minutes > 0L) {
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(minutes).append('m');
        }
        if (seconds > 0L || out.length() == 0) {
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(seconds).append('s');
        }
        return out.toString();
    }

    /**
     * Called from the async chat event: updates the activity clock and schedules any AFK exit
     * or countdown cancellation on the main thread.
     */
    public void markChat(Player player) {
        UUID uuid = player.getUniqueId();
        lastActivity.put(uuid, System.currentTimeMillis());
        if (pendingCountdowns.containsKey(uuid)) {
            Bukkit.getScheduler().runTask(plugin, () -> cancelCountdown(player, true));
        }
        if (afkPlayers.contains(uuid)) {
            Bukkit.getScheduler().runTask(plugin, () -> autoClear(player));
        }
    }

    private void noteActivity(Player player) {
        UUID uuid = player.getUniqueId();
        lastActivity.put(uuid, System.currentTimeMillis());
        if (pendingCountdowns.containsKey(uuid)) {
            cancelCountdown(player, true);
        }
        if (afkPlayers.contains(uuid)) {
            autoClear(player);
        }
    }

    private void tickAutoAfk() {
        long now = System.currentTimeMillis();
        long threshold = autoAfkMillis;
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            if (afkPlayers.contains(uuid) || pendingCountdowns.containsKey(uuid)) {
                continue;
            }
            if (!roles.isAutoAfkEnabled(uuid)) {
                continue;
            }
            Long last = lastActivity.get(uuid);
            if (last == null) {
                lastActivity.put(uuid, now);
                continue;
            }
            if (now - last >= threshold) {
                setAfk(player, true, null, true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && afkPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onKnockback(EntityKnockbackEvent event) {
        if (event.getEntity() instanceof Player player && afkPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityTarget(EntityTargetEvent event) {
        if (event.getTarget() instanceof Player player && afkPlayers.contains(player.getUniqueId())) {
            event.setTarget(null);
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        if (from.getBlockX() == to.getBlockX()
                && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ()) {
            return;
        }

        Player player = event.getPlayer();
        if (!hasMovementInput(player)) {
            // Pushes from mobs, entity cramming, or other players are not the player moving.
            return;
        }
        UUID uuid = player.getUniqueId();
        lastActivity.put(uuid, System.currentTimeMillis());
        if (pendingCountdowns.containsKey(uuid)) {
            cancelCountdown(player, true);
            return;
        }
        if (afkPlayers.contains(uuid)) {
            autoClear(player);
        }
    }

    private static boolean hasMovementInput(Player player) {
        Input input = player.getCurrentInput();
        if (input == null) {
            return true;
        }
        return input.isForward() || input.isBackward() || input.isLeft()
                || input.isRight() || input.isJump();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        noteActivity(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        noteActivity(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        noteActivity(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) {
            noteActivity(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        // Typing a command counts as activity, but must not cancel an /afk countdown that the
        // command itself (such as /afk) is about to start or stop.
        lastActivity.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
   }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        lastActivity.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        remove(event.getPlayer());
    }

    private void broadcastExcept(Player except, Component message) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.equals(except)) {
                online.sendMessage(message);
            }
        }
        Bukkit.getConsoleSender().sendMessage(message);
    }
}

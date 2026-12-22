package postworlddiary.c0ral.tablist;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralPlugin;

import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders the 2b2t-style tab list header. Parsed MiniMessage components are cached and each
 * player only receives a new packet when the rendered header/footer actually changes.
 */
public final class TablistManager implements Listener {

    private final C0ralPlugin plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private final Map<UUID, String> lastSent = new ConcurrentHashMap<>();
    private BukkitTask task;
    private String detectedAddress;
    private String cachedKey;
    private Component cachedHeader = Component.empty();
    private Component cachedFooter = Component.empty();

    public TablistManager(C0ralPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();

        if (!plugin.getConfig().getBoolean("tablist.enabled", true)) {
            Component empty = Component.empty();
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.sendPlayerListHeaderAndFooter(empty, empty);
            }
            lastSent.clear();
            return;
        }

        long interval = Math.max(1L, plugin.getConfig().getLong("tablist.update-interval", 20L));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 1L, interval);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastSent.remove(event.getPlayer().getUniqueId());
    }

    public void updateAll() {
        if (task == null) {
            return;
        }
        Render render = currentRender();
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            if (!render.key().equals(lastSent.get(uuid))) {
                player.sendPlayerListHeaderAndFooter(render.header(), render.footer());
                lastSent.put(uuid, render.key());
            }
        }
    }

    /**
     * Immediately refreshes the tab list for a single player.
     */
    public void refresh(@NotNull Player player) {
        if (task == null) {
            return;
        }
        Render render = currentRender();
        player.sendPlayerListHeaderAndFooter(render.header(), render.footer());
        lastSent.put(player.getUniqueId(), render.key());
    }

    private Render currentRender() {
        List<String> headerLines = plugin.getConfig().getStringList("tablist.header");
        List<String> footerLines = plugin.getConfig().getStringList("tablist.footer");
        int padding = Math.max(0, plugin.getConfig().getInt("tablist.padding", 2));
        String serverIp = serverIp();
        String players = String.valueOf(Bukkit.getOnlinePlayers().size());
        String maxPlayers = String.valueOf(Bukkit.getMaxPlayers());
        String tps = formatTps(Bukkit.getTPS()[0]);

        String key = serverIp + '\u0000' + players + '\u0000' + maxPlayers + '\u0000' + tps
                + '\u0000' + padding + '\u0000' + String.join("\n", headerLines)
                + '\u0001' + String.join("\n", footerLines);
        if (key.equals(cachedKey)) {
            return new Render(cachedHeader, cachedFooter, key);
        }

        cachedHeader = renderLines(headerLines, padding, serverIp, players, maxPlayers, tps);
        cachedFooter = renderLines(footerLines, padding, serverIp, players, maxPlayers, tps);
        cachedKey = key;
        return new Render(cachedHeader, cachedFooter, key);
    }

    private Component renderLines(List<String> lines, int padding, String serverIp,
                                  String players, String maxPlayers, String tps) {
        String pad = padding == 0 ? "" : " ".repeat(padding);
        Component result = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                result = result.append(Component.newline());
            }
            String line = lines.get(i);
            if (!line.isBlank()) {
                line = pad + line + pad;
            }
            result = result.append(miniMessage.deserialize(applyPlaceholders(
                    line, serverIp, players, maxPlayers, tps)));
        }
        return result;
    }

    private String applyPlaceholders(String line, String serverIp, String players,
                                     String maxPlayers, String tps) {
        return line
                .replace("%server-ip%", serverIp)
                .replace("%players%", players)
                .replace("%max-players%", maxPlayers)
                .replace("%tps%", tps);
    }

    private String serverIp() {
        String configured = plugin.getConfig().getString("tablist.server-ip", "auto");
        if (configured != null && !configured.isBlank() && !configured.equalsIgnoreCase("auto")) {
            return configured;
        }

        if (detectedAddress == null) {
            detectedAddress = detectAddress() + ":" + Bukkit.getPort();
        }
        return detectedAddress;
    }

    private String detectAddress() {
        String boundAddress = Bukkit.getIp();
        if (!boundAddress.isBlank() && !isWildcardAddress(boundAddress)) {
            return boundAddress;
        }

        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(InetAddress.getByName("8.8.8.8"), 53);
            InetAddress localAddress = socket.getLocalAddress();
            if (localAddress instanceof Inet4Address
                    && !localAddress.isLoopbackAddress()
                    && !localAddress.isAnyLocalAddress()) {
                return localAddress.getHostAddress();
            }
        } catch (Exception ignored) {
            // Fall through to interface enumeration below.
        }

        String fallback = null;
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface networkInterface = interfaces.nextElement();
                if (!networkInterface.isUp() || networkInterface.isLoopback()) {
                    continue;
                }

                for (InterfaceAddress interfaceAddress : networkInterface.getInterfaceAddresses()) {
                    InetAddress address = interfaceAddress.getAddress();
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress()) {
                        continue;
                    }
                    if (address.isSiteLocalAddress()) {
                        return address.getHostAddress();
                    }
                    if (fallback == null) {
                        fallback = address.getHostAddress();
                    }
                }
            }
        } catch (SocketException ignored) {
            // Fall through to localhost below.
        }

        return fallback != null ? fallback : "localhost";
    }

    private boolean isWildcardAddress(String address) {
        return address.equals("0.0.0.0")
                || address.equals("::")
                || address.equals("0:0:0:0:0:0:0:0");
    }

    private String formatTps(double tps) {
        return String.format(Locale.ROOT, "%.1f", Math.min(20.0, tps));
    }

    private record Render(Component header, Component footer, String key) {
    }
}

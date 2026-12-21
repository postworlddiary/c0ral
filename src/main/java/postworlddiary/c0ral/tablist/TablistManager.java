package postworlddiary.c0ral.tablist;

import postworlddiary.c0ral.C0ralPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/**
 * Renders the 2b2t-style tab list header. The header lines and placeholders are configurable.
 */
public final class TablistManager {

    private final C0ralPlugin plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private BukkitTask task;
    private String detectedAddress;

    public TablistManager(C0ralPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();

        if (!plugin.getConfig().getBoolean("tablist.enabled", true)) {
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

    public void updateAll() {
        Component header = header();
        Component footer = footer();

        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendPlayerListHeaderAndFooter(header, footer);
        }
    }

    /**
     * Immediately refreshes the tab list for a single player.
     */
    public void refresh(@NotNull Player player) {
        if (task != null) {
            player.sendPlayerListHeaderAndFooter(header(), footer());
        }
    }

    private Component header() {
        return renderLines(plugin.getConfig().getStringList("tablist.header"));
    }

    private Component footer() {
        return renderLines(plugin.getConfig().getStringList("tablist.footer"));
    }

    private Component renderLines(List<String> lines) {
        int padding = Math.max(0, plugin.getConfig().getInt("tablist.padding", 2));
        String pad = " ".repeat(padding);

        Component result = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                result = result.append(Component.newline());
            }

            String line = lines.get(i);
            if (!line.isBlank()) {
                line = pad + line + pad;
            }
            result = result.append(miniMessage.deserialize(applyPlaceholders(line)));
        }
        return result;
    }

    private String applyPlaceholders(String line) {
        return line
                .replace("%server-ip%", serverIp())
                .replace("%players%", String.valueOf(Bukkit.getOnlinePlayers().size()))
                .replace("%max-players%", String.valueOf(Bukkit.getMaxPlayers()))
                .replace("%tps%", formatTps(Bukkit.getTPS()[0]));
    }

    private String serverIp() {
        String configured = plugin.getConfig().getString("tablist.server-ip", "auto");
        if (configured != null && !configured.isBlank() && !configured.equalsIgnoreCase("auto")) {
            return configured;
        }

        // "auto" shows the address the server is actually listening on. When server-ip is empty
        // (the common case, meaning "bind all interfaces"), use the machine's LAN address instead
        // of a made-up hostname, and fall back to localhost if there is no usable address.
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

        // Ask the OS which local address it would use for outbound traffic. This avoids
        // accidentally picking a Docker/VPN bridge when enumerating interfaces.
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
}

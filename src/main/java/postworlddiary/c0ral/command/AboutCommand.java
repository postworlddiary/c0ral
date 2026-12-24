package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.update.UpdateChecker;

import java.lang.management.ManagementFactory;

/**
 * /about shows the c0ral version link, server uptime, plugin count, and any available update.
 */
public final class AboutCommand implements BasicCommand {

    private static final String LINK = "https://github.com/postworlddiary/c0ral";

    private final C0ralPlugin plugin;
    private final UpdateChecker updateChecker;

    public AboutCommand(C0ralPlugin plugin, UpdateChecker updateChecker) {
        this.plugin = plugin;
        this.updateChecker = updateChecker;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        show(source.getSender());
    }

    public void show(CommandSender sender) {

        long totalHours = ManagementFactory.getRuntimeMXBean().getUptime() / 3_600_000L;
        long days = totalHours / 24L;
        long hours = totalHours % 24L;
        int plugins = Bukkit.getPluginManager().getPlugins().length;
        String versionText = plugin.getPluginMeta().getVersion();

        Component version = Component.text("[ver " + versionText + "]", NamedTextColor.GRAY)
                .decorate(TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.openUrl(LINK))
                .hoverEvent(HoverEvent.showText(
                        Component.text("Click to open: " + LINK, NamedTextColor.GRAY)));

        Component message = Component.empty()
                .append(Component.text("c0ral ", C0ralColors.BRAND))
                .append(version)
                .append(Component.newline())
                .append(Component.text("Server uptime: ", NamedTextColor.GRAY))
                .append(Component.text(days + " days " + hours + " hours", NamedTextColor.WHITE))
                .append(Component.newline())
                .append(Component.text("Plugins installed: ", NamedTextColor.GRAY))
                .append(Component.text(String.valueOf(plugins), NamedTextColor.WHITE));

        UpdateChecker.UpdateInfo update = updateChecker.availableUpdate();
        if (update != null) {
            Component updateLine = Component.text("An update for ", NamedTextColor.WHITE)
                    .append(Component.text("c0ral", C0ralColors.BRAND))
                    .append(Component.text(" is available. (", NamedTextColor.WHITE))
                    .append(Component.text(update.version(), NamedTextColor.GRAY)
                            .decorate(TextDecoration.UNDERLINED)
                            .clickEvent(ClickEvent.openUrl(update.url()))
                            .hoverEvent(HoverEvent.showText(
                                    Component.text("Click to open: " + update.url(), NamedTextColor.GRAY))))
                    .append(Component.text(")", NamedTextColor.WHITE));
            message = message.append(Component.newline()).append(updateLine);
        }

        sender.sendMessage(Component.empty());
        sender.sendMessage(message);
        sender.sendMessage(Component.empty());
    }
}

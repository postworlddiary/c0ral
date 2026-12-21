package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.update.UpdateChecker;

import java.util.Locale;

/**
 * /c0ral (alias /coral) shows the c0ral help page, or runs /c0ral update.
 */
public final class C0ralHelpCommand implements BasicCommand {

    private static final String UPDATE_PERMISSION = "c0ral.admin.update";

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final UpdateChecker updateChecker;

    public C0ralHelpCommand(C0ralPlugin plugin, RoleManager roles, UpdateChecker updateChecker) {
        this.plugin = plugin;
        this.roles = roles;
        this.updateChecker = updateChecker;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (args.length >= 1 && args[0].toLowerCase(Locale.ROOT).equals("update")) {
            handleUpdate(sender);
            return;
        }
        sender.sendMessage(C0ralHelp.component());
    }

    private void handleUpdate(CommandSender sender) {
        if (!roles.hasPermission(sender, UPDATE_PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /c0ral update.", NamedTextColor.RED));
            return;
        }

        sender.sendMessage(brand(" checking for updates...", NamedTextColor.GRAY));
        updateChecker.refresh(info -> {
            if (info == null) {
                if (updateChecker.lastCheckFailed()) {
                    sender.sendMessage(brand(" could not check for updates. See console.",
                            NamedTextColor.RED));
                } else {
                    sender.sendMessage(brand(" is already on the latest version ("
                            + plugin.getPluginMeta().getVersion() + ").", NamedTextColor.GREEN));
                }
                return;
            }

            if (!info.canInstall()) {
                sender.sendMessage(brand(" " + info.version()
                        + " is available, but it has no verified jar asset. Open:", NamedTextColor.YELLOW));
                Component link = Component.text(info.url(), NamedTextColor.AQUA)
                        .clickEvent(ClickEvent.openUrl(info.url()))
                        .hoverEvent(HoverEvent.showText(
                                Component.text("Click to open: " + info.url(), NamedTextColor.GRAY)));
                sender.sendMessage(link);
                return;
            }

            sender.sendMessage(brand(" downloading and verifying " + info.version() + "...",
                    NamedTextColor.GRAY));
            updateChecker.downloadAndInstall(info, result -> sender.sendMessage(brand(
                    " " + result.message(),
                    result.success() ? NamedTextColor.GREEN : NamedTextColor.RED)));
        });
    }

    private static Component brand(String text, NamedTextColor color) {
        return Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(text, color));
    }
}

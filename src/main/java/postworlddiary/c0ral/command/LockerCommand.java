package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.locker.LockerManager;
import postworlddiary.c0ral.profile.ProfileManager;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /locker (alias /l) toggles container locker mode, or allows or removes trusted players who
 * can open your locked containers.
 */
public final class LockerCommand implements BasicCommand {

    private final LockerManager locker;
    private final ProfileManager profiles;

    public LockerCommand(LockerManager locker, ProfileManager profiles) {
        this.locker = locker;
        this.profiles = profiles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use /locker.", NamedTextColor.RED));
            return;
        }

        if (args.length == 0) {
            boolean enabled = locker.toggleLockerMode(player);
            player.sendMessage(brand(enabled
                    ? " locker mode enabled. Right-click your own containers to lock or unlock them."
                    : " locker mode disabled.", enabled ? NamedTextColor.GREEN : NamedTextColor.GRAY));
            return;
        }

        String subcommand = args[0].toLowerCase(Locale.ROOT);
        boolean allow = subcommand.equals("allow") || subcommand.equals("add");
        boolean remove = subcommand.equals("remove");
        if (!allow && !remove) {
            sendUsage(player);
            return;
        }
        if (args.length != 2) {
            sendUsage(player);
            return;
        }

        String name = args[1];
        OfflinePlayer target = resolve(name);
        if (target == null) {
            player.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }
        if (target.getUniqueId().equals(player.getUniqueId())) {
            player.sendMessage(Component.text("You cannot change access for yourself.", NamedTextColor.RED));
            return;
        }
        String targetName = target.getName() != null ? target.getName() : name;

        if (allow) {
            boolean changed = locker.addTrusted(player.getUniqueId(), target.getUniqueId());
            player.sendMessage(brand(changed
                    ? " " + targetName + " can now access your locked containers."
                    : " " + targetName + " can already access your locked containers.",
                    changed ? NamedTextColor.GREEN : NamedTextColor.GRAY));
        } else {
            boolean changed = locker.removeTrusted(player.getUniqueId(), target.getUniqueId());
            player.sendMessage(brand(changed
                    ? " removed " + targetName + " from your trusted containers list."
                    : " " + targetName + " is not on your trusted containers list.",
                    changed ? NamedTextColor.GREEN : NamedTextColor.RED));
        }
    }

    private OfflinePlayer resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }
        ProfileManager.ProfileData profile = profiles.findByName(name);
        if (profile != null) {
            return Bukkit.getOfflinePlayer(profile.uuid());
        }
        return Bukkit.getOfflinePlayerIfCached(name);
    }

    private void sendUsage(Player player) {
        player.sendMessage(Component.text(
                "Usage: /locker (toggle), /locker allow <player>, or /locker remove <player>",
                NamedTextColor.RED));
    }

    private static Component brand(String text, NamedTextColor color) {
        return Component.text("c0ral", C0ralColors.BRAND).append(Component.text(text, color));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return List.of("allow", "remove").stream()
                    .filter(value -> value.startsWith(prefix))
                    .toList();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("allow") || args[0].equalsIgnoreCase("remove"))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        }
        return List.of();
    }
}

package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerKickEvent;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.moderation.ModerationManager;
import postworlddiary.c0ral.moderation.ModerationMessages;
import postworlddiary.c0ral.moderation.ModerationSupport;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /kick &lt;player&gt; [reason] records the kick in player history and kicks them with a bold red
 * screen.
 */
public final class KickCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.moderation.kick";

    private final ModerationManager moderation;
    private final ProfileManager profiles;
    private final RoleManager roles;

    public KickCommand(ModerationManager moderation, ProfileManager profiles, RoleManager roles) {
        this.moderation = moderation;
        this.profiles = profiles;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!ModerationSupport.requirePermission(roles, sender, PERMISSION, "kick")) {
            return;
        }
        if (args.length < 1) {
            sender.sendMessage(Component.text("Usage: /kick <player> [reason]", NamedTextColor.RED));
            return;
        }

        String requested = args[0];
        OfflinePlayer target = ModerationSupport.resolve(moderation, profiles, requested);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }
        Player online = Bukkit.getPlayer(target.getUniqueId());
        if (online == null) {
            sender.sendMessage(Component.text("That player is not online.", NamedTextColor.RED));
            return;
        }

        String name = ModerationSupport.displayName(target, requested);
        String reason = args.length >= 2
                ? ModerationSupport.joinArgs(args, 1)
                : "Kicked by staff";
        moderation.recordKick(target.getUniqueId(), name, ModerationSupport.issuer(sender), reason);
        online.kick(ModerationMessages.kickScreen(reason), PlayerKickEvent.Cause.KICKED);

        sender.sendMessage(Component.text("Kicked ", NamedTextColor.GREEN)
                .append(Component.text(name, NamedTextColor.WHITE))
                .append(Component.text(" - " + reason, NamedTextColor.GRAY)));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }
}

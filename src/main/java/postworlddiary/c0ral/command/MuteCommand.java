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
import postworlddiary.c0ral.moderation.ModerationDuration;
import postworlddiary.c0ral.moderation.ModerationManager;
import postworlddiary.c0ral.moderation.ModerationMessages;
import postworlddiary.c0ral.moderation.ModerationSupport;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /mute &lt;player&gt; [duration] [reason] and /unmute &lt;player&gt;.
 */
public final class MuteCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.moderation.mute";

    private final ModerationManager moderation;
    private final ProfileManager profiles;
    private final RoleManager roles;
    private final Kind kind;

    public MuteCommand(ModerationManager moderation, ProfileManager profiles, RoleManager roles,
                       Kind kind) {
        this.moderation = moderation;
        this.profiles = profiles;
        this.roles = roles;
        this.kind = kind;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!ModerationSupport.requirePermission(roles, sender, PERMISSION, label())) {
            return;
        }
        if (args.length < 1) {
            sender.sendMessage(Component.text(usage(), NamedTextColor.RED));
            return;
        }

        String requested = args[0];
        OfflinePlayer target = ModerationSupport.resolve(moderation, profiles, requested);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }
        String name = ModerationSupport.displayName(target, requested);
        String issuer = ModerationSupport.issuer(sender);

        if (kind == Kind.UNMUTE) {
            boolean changed = moderation.unmute(target.getUniqueId(), issuer);
            if (!changed) {
                sender.sendMessage(Component.text(name + " is not muted.", NamedTextColor.RED));
                return;
            }
            Player online = Bukkit.getPlayer(target.getUniqueId());
            if (online != null) {
                online.sendMessage(Component.text("You have been unmuted.", NamedTextColor.GREEN));
            }
            sender.sendMessage(Component.text("Unmuted ", NamedTextColor.GREEN)
                    .append(Component.text(name, NamedTextColor.WHITE))
                    .append(Component.text(".", NamedTextColor.GREEN)));
            return;
        }

        long duration = 0L;
        int reasonIndex = 1;
        if (args.length >= 2) {
            ModerationSupport.DurationArg parsed =
                    ModerationSupport.parseDurationToken(args[1], 2);
            if (parsed != null) {
                duration = parsed.millis();
                reasonIndex = parsed.reasonIndex();
            }
        }
        String reason = ModerationSupport.joinArgs(args, reasonIndex);

        ModerationManager.Action action = moderation.mute(
                target.getUniqueId(), name, issuer, reason, duration);

        Player online = Bukkit.getPlayer(target.getUniqueId());
        if (online != null) {
            online.sendMessage(ModerationMessages.mutedScreen(action));
        }

        Component confirmation = Component.text("Muted ", NamedTextColor.GREEN)
                .append(Component.text(name, NamedTextColor.WHITE));
        if (action.permanent()) {
            confirmation = confirmation.append(Component.text(" permanently", NamedTextColor.GREEN));
        } else {
            confirmation = confirmation
                    .append(Component.text(" for ", NamedTextColor.GREEN))
                    .append(Component.text(ModerationDuration.format(duration), NamedTextColor.WHITE))
                    .append(Component.text(" (expires " + ModerationMessages.formatDate(action.expires())
                            + ")", NamedTextColor.GRAY));
        }
        if (!reason.isBlank()) {
            confirmation = confirmation.append(Component.text(" - " + reason, NamedTextColor.GRAY));
        }
        sender.sendMessage(confirmation.append(Component.text(".", NamedTextColor.GREEN)));
    }

    private String label() {
        return kind == Kind.MUTE ? "mute" : "unmute";
    }

    private String usage() {
        return kind == Kind.MUTE
                ? "Usage: /mute <player> [duration|permanent] [reason]"
                : "Usage: /unmute <player>";
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        }
        if (args.length == 2 && kind == Kind.MUTE) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return List.of("perm", "1h", "1d", "7d", "30d").stream()
                    .filter(value -> value.startsWith(prefix))
                    .toList();
        }
        return List.of();
    }

    public enum Kind {
        MUTE,
        UNMUTE
    }
}

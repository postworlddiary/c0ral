package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.moderation.ModerationManager;
import postworlddiary.c0ral.moderation.ModerationMessages;
import postworlddiary.c0ral.moderation.ModerationSupport;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.profile.ProfileRenderer;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /history &lt;player&gt; shows a player's profile, disciplinary history, last IP, last seen time,
 * aliases, and other accounts that connected from the same IP.
 */
public final class HistoryCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.moderation.history";

    private final ModerationManager moderation;
    private final ProfileManager profiles;
    private final NicknameManager nicknames;
    private final RoleManager roles;

    public HistoryCommand(ModerationManager moderation, ProfileManager profiles,
                          NicknameManager nicknames, RoleManager roles) {
        this.moderation = moderation;
        this.profiles = profiles;
        this.nicknames = nicknames;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!ModerationSupport.requirePermission(roles, sender, PERMISSION, "history")) {
            return;
        }
        if (args.length != 1) {
            sender.sendMessage(Component.text("Usage: /history <player>", NamedTextColor.RED));
            return;
        }

        String requested = args[0];
        OfflinePlayer target = ModerationSupport.resolve(moderation, profiles, requested);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }

        String name = ModerationSupport.displayName(target, requested);
        java.util.UUID uuid = target.getUniqueId();
        boolean online = Bukkit.getPlayer(uuid) != null;
        ProfileManager.ProfileData data = profiles.get(uuid);
        String realName = target.getName() != null ? target.getName() : name;
        long joined = data != null && data.joined() > 0L ? data.joined() : target.getFirstPlayed();
        long lastSeen;
        if (online) {
            lastSeen = System.currentTimeMillis();
        } else if (data != null && data.lastSeen() > 0L) {
            lastSeen = data.lastSeen();
        } else if (moderation.lastSeen(uuid) > 0L) {
            lastSeen = moderation.lastSeen(uuid);
        } else {
            lastSeen = target.getLastSeen();
        }

        Component profile = ProfileRenderer.render(
                realName,
                nicknames.getNickname(uuid),
                joined,
                lastSeen,
                data != null ? data.pronouns() : null,
                data != null ? data.discord() : null,
                data != null ? data.country() : null,
                data != null ? data.bio() : null);

        Component history = Component.text("-------- ", NamedTextColor.DARK_GRAY)
                .append(Component.text("Moderation history", NamedTextColor.WHITE))
                .append(Component.text(" --------", NamedTextColor.DARK_GRAY));

        List<ModerationManager.Action> actions = moderation.actions(uuid);
        if (actions.isEmpty()) {
            history = history.append(Component.newline())
                    .append(Component.text("No moderation history.", NamedTextColor.WHITE));
        } else {
            for (ModerationManager.Action action : actions) {
                history = history.append(Component.newline())
                        .append(ModerationMessages.historyLine(action));
            }
        }

        String lastIp = moderation.lastIp(uuid);
        List<String> aliases = moderation.aliases(uuid);
        List<String> alts = moderation.alts(uuid);

        history = history
                .append(Component.newline())
                .append(Component.newline())
                .append(line("Last IP: ", lastIp == null || lastIp.isBlank() ? "Unknown" : lastIp))
                .append(Component.newline())
                .append(line("Last seen: ", online ? "Now" : ModerationMessages.formatDate(lastSeen)))
                .append(Component.newline())
                .append(line("Aliases: ", aliases.isEmpty() ? "None" : String.join(", ", aliases)))
                .append(Component.newline())
                .append(line("Alts (same IP): ", alts.isEmpty() ? "None" : String.join(", ", alts)));

        sender.sendMessage(profile.append(Component.newline()).append(Component.newline()).append(history));
    }

    private static Component line(String label, String value) {
        return Component.text(label, NamedTextColor.GRAY)
                .append(Component.text(value, NamedTextColor.WHITE).decoration(
                        TextDecoration.ITALIC, false));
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

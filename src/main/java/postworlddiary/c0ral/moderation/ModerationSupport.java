package postworlddiary.c0ral.moderation;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Arrays;
import java.util.UUID;

/**
 * Shared helpers for moderation commands.
 */
public final class ModerationSupport {

    private ModerationSupport() {
    }

    public static OfflinePlayer resolve(ModerationManager moderation, ProfileManager profiles,
                                        String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }
        UUID uuid = moderation.findUuidByName(name);
        if (uuid != null) {
            return Bukkit.getOfflinePlayer(uuid);
        }
        ProfileManager.ProfileData profile = profiles.findByName(name);
        if (profile != null) {
            return Bukkit.getOfflinePlayer(profile.uuid());
        }
        return Bukkit.getOfflinePlayerIfCached(name);
    }

    public static String displayName(OfflinePlayer target, String fallback) {
        String name = target != null ? target.getName() : null;
        return name != null && !name.isBlank() ? name : fallback;
    }

    public static String issuer(CommandSender sender) {
        return sender instanceof Player player ? player.getName() : "Console";
    }

    public static String joinArgs(String[] args, int start) {
        if (args == null || start >= args.length) {
            return "";
        }
        return String.join(" ", Arrays.copyOfRange(args, start, args.length)).trim();
    }

    public static boolean requirePermission(RoleManager roles, CommandSender sender, String node,
                                            String label) {
        if (roles.hasPermission(sender, node) || roles.hasPermission(sender, "c0ral.moderation")) {
            return true;
        }
        sender.sendMessage(Component.text(
                "You do not have permission to use /" + label + ".", NamedTextColor.RED));
        return false;
    }

    public record DurationArg(long millis, int reasonIndex) {
    }

    /**
     * Parses a duration or the keyword "permanent" at the start of a moderation command. Returns
     * null when the token is not a duration, so the caller can treat it as the start of the reason.
     */
    public static DurationArg parseDurationToken(String token, int reasonIndex) {
        if (token == null) {
            return null;
        }
        if (token.equalsIgnoreCase("perm") || token.equalsIgnoreCase("permanent")) {
            return new DurationArg(0L, reasonIndex);
        }
        Long millis = ModerationDuration.parse(token);
        if (millis == null) {
            return null;
        }
        return new DurationArg(millis, reasonIndex);
    }
}

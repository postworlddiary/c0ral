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
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.tablist.TablistManager;
import postworlddiary.c0ral.text.LegacyText;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /role &lt;username&gt; [role] assigns roles and shows player roles. /role manage opens the
 * dialog role manager, and /role create|delete|info|setprefix|setcolor|setprefixcolor|addperm|removeperm
 * cover PermissionsEX-style role editing from chat.
 */
public final class RoleCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.admin.roles";
    private static final List<String> SUBCOMMANDS = List.of(
            "manage", "help", "list", "info", "create", "delete", "setprefix", "setcolor",
            "setprefixcolor", "addperm", "removeperm");
    private static final List<String> COLOR_SUGGESTIONS = List.of(
            "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple",
            "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple",
            "yellow", "white");
    private static final List<String> PERMISSION_SUGGESTIONS = List.of(
            "c0ral.tps", "c0ral.name", "c0ral.name.admin", "c0ral.realname", "c0ral.seen",
            "c0ral.profile", "c0ral.afk", "c0ral.msg", "c0ral.mail", "c0ral.visitor", "c0ral.backup",
            "c0ral.amnesia", "c0ral.moderation", "c0ral.admin.*", "c0ral.*", "*");

    private final RoleManager roles;
    private final NicknameManager nicknames;
    private final AfkManager afk;
    private final TablistManager tablist;
    private final RoleManagerDialog roleDialog;

    public RoleCommand(RoleManager roles, NicknameManager nicknames, AfkManager afk,
                       TablistManager tablist, RoleManagerDialog roleDialog) {
        this.roles = roles;
        this.nicknames = nicknames;
        this.afk = afk;
        this.tablist = tablist;
        this.roleDialog = roleDialog;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();

        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /role.", NamedTextColor.RED));
            return;
        }

        if (args.length == 0) {
            if (sender instanceof Player player) {
                roleDialog.open(player);
            } else {
                sendUsage(sender);
            }
            return;
        }

        String subcommand = args[0].toLowerCase(Locale.ROOT);
        switch (subcommand) {
            case "manage", "gui", "edit" -> handleManage(sender, args);
            case "help", "?" -> sender.sendMessage(C0ralHelp.roleComponent());
            case "list" -> handleList(sender, args);
            case "info", "perms" -> handleInfo(sender, args);
            case "create" -> handleCreate(sender, args);
            case "delete" -> handleDelete(sender, args);
            case "setprefix" -> handleSetPrefix(sender, args);
            case "setcolor" -> handleSetColor(sender, args);
            case "setprefixcolor" -> handleSetPrefixColor(sender, args);
            case "addperm" -> handlePermission(sender, args, true);
            case "removeperm" -> handlePermission(sender, args, false);
            default -> handlePlayerRole(sender, args);
        }
    }

    private void handleManage(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text(
                    "Only players can open the role manager dialog.", NamedTextColor.RED));
            return;
        }
        if (args.length > 2) {
            sender.sendMessage(Component.text("Usage: /role manage [role]", NamedTextColor.RED));
            return;
        }
        if (args.length == 2) {
            roleDialog.openEdit(player, args[1]);
        } else {
            roleDialog.open(player);
        }
    }

    private void handleList(CommandSender sender, String[] args) {
        if (args.length != 1) {
            sender.sendMessage(Component.text("Usage: /role list", NamedTextColor.RED));
            return;
        }
        List<String> names = roles.roleNames();
        sender.sendMessage(Component.text("Roles: ", NamedTextColor.WHITE)
                .append(Component.text(String.join(", ", names), NamedTextColor.WHITE)));
    }

    private void handleInfo(CommandSender sender, String[] args) {
        if (args.length != 2) {
            sender.sendMessage(Component.text("Usage: /role info <role>", NamedTextColor.RED));
            return;
        }
        RoleManager.RoleView view = roles.getRole(args[1]);
        if (view == null) {
            unknownRole(sender, args[1]);
            return;
        }
        sender.sendMessage(Component.text("Role ", NamedTextColor.WHITE)
                .append(Component.text(view.name(), NamedTextColor.WHITE)));
        sender.sendMessage(Component.text("  Prefix: ", NamedTextColor.GRAY)
                .append(view.prefix().isBlank()
                        ? Component.text("(none)", NamedTextColor.WHITE)
                        : LegacyText.parse(view.prefix()).colorIfAbsent(NamedTextColor.WHITE)));
        sender.sendMessage(Component.text("  Prefix color: ", NamedTextColor.GRAY)
                .append(Component.text(view.prefixColor(), NamedTextColor.WHITE)));
        sender.sendMessage(Component.text("  Name color: ", NamedTextColor.GRAY)
                .append(Component.text(view.color(), NamedTextColor.WHITE)));
        String permissions = view.permissions().isEmpty()
                ? "(none)"
                : String.join(", ", view.permissions());
        sender.sendMessage(Component.text("  Permissions (" + view.permissions().size() + "): ",
                        NamedTextColor.GRAY)
                .append(Component.text(permissions, NamedTextColor.WHITE)));
    }

    private void handleCreate(CommandSender sender, String[] args) {
        if (args.length != 2) {
            sender.sendMessage(Component.text("Usage: /role create <role>", NamedTextColor.RED));
            return;
        }
        String name = args[1].trim().toLowerCase(Locale.ROOT);
        if (!RoleManager.isValidRoleName(name)) {
            sender.sendMessage(Component.text(
                    "Role names must be 1-32 characters using lowercase letters, numbers, underscores, or dashes.",
                    NamedTextColor.RED));
            return;
        }
        if (roles.roleExists(name)) {
            sender.sendMessage(Component.text("A role named " + name + " already exists.",
                    NamedTextColor.RED));
            return;
        }

        RoleManager.RoleView base = roles.getRole("default");
        List<String> permissions = base == null ? List.of() : base.permissions();
        if (!roles.createRole(name, "", "white", "white", permissions)) {
            sender.sendMessage(Component.text("Could not create role " + name + ".", NamedTextColor.RED));
            return;
        }
        refreshDisplays();
        sender.sendMessage(brand(" role " + name + " created with the default role's commands. "
                + "Use /role manage to customize it.", NamedTextColor.GREEN));
    }

    private void handleDelete(CommandSender sender, String[] args) {
        if (args.length != 2) {
            sender.sendMessage(Component.text("Usage: /role delete <role>", NamedTextColor.RED));
            return;
        }
        String name = args[1].trim().toLowerCase(Locale.ROOT);
        if (!roles.roleExists(name)) {
            unknownRole(sender, args[1]);
            return;
        }
        if (name.equals("default") || name.equals("admin")) {
            sender.sendMessage(Component.text(
                    "The default and admin roles cannot be deleted.", NamedTextColor.RED));
            return;
        }
        if (!roles.deleteRole(name)) {
            sender.sendMessage(Component.text("Could not delete role " + name + ".", NamedTextColor.RED));
            return;
        }
        refreshDisplays();
        sender.sendMessage(brand(" role " + name + " deleted. Players using it were moved to default.",
                NamedTextColor.GREEN));
    }

    private void handleSetPrefix(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Component.text("Usage: /role setprefix <role> <prefix|none>",
                    NamedTextColor.RED));
            return;
        }
        RoleManager.RoleView view = roles.getRole(args[1]);
        if (view == null) {
            unknownRole(sender, args[1]);
            return;
        }
        String prefix = joinArgs(args, 2);
        if (prefix.equalsIgnoreCase("none")) {
            prefix = "";
        }
        if (!roles.updateRole(view.name(), prefix, view.prefixColor(), view.color(), view.permissions())) {
            sender.sendMessage(Component.text("Could not update role " + view.name() + ".",
                    NamedTextColor.RED));
            return;
        }
        refreshDisplays();
        sender.sendMessage(Component.text("Prefix for role " + view.name() + " set to ",
                NamedTextColor.GREEN)
                .append(prefix.isBlank()
                        ? Component.text("(none)", NamedTextColor.WHITE)
                        : LegacyText.parse(prefix).colorIfAbsent(NamedTextColor.WHITE))
                .append(Component.text(".", NamedTextColor.GREEN)));
    }

    private void handleSetColor(CommandSender sender, String[] args) {
        if (args.length != 3) {
            sender.sendMessage(Component.text("Usage: /role setcolor <role> <color>", NamedTextColor.RED));
            return;
        }
        RoleManager.RoleView view = roles.getRole(args[1]);
        if (view == null) {
            unknownRole(sender, args[1]);
            return;
        }
        if (!roles.isValidColor(args[2])) {
            sender.sendMessage(Component.text(
                    "Color must be a named color (red, aqua, gold) or hex like #ff8800.",
                    NamedTextColor.RED));
            return;
        }
        if (!roles.updateRole(view.name(), view.prefix(), view.prefixColor(), args[2], view.permissions())) {
            sender.sendMessage(Component.text("Could not update role " + view.name() + ".",
                    NamedTextColor.RED));
            return;
        }
        refreshDisplays();
        sender.sendMessage(Component.text("Name color for role " + view.name() + " set to "
                + args[2] + ".", NamedTextColor.GREEN));
    }

    private void handleSetPrefixColor(CommandSender sender, String[] args) {
        if (args.length != 3) {
            sender.sendMessage(Component.text("Usage: /role setprefixcolor <role> <color>",
                    NamedTextColor.RED));
            return;
        }
        RoleManager.RoleView view = roles.getRole(args[1]);
        if (view == null) {
            unknownRole(sender, args[1]);
            return;
        }
        if (!roles.isValidColor(args[2])) {
            sender.sendMessage(Component.text(
                    "Color must be a named color (red, aqua, gold) or hex like #ff8800.",
                    NamedTextColor.RED));
            return;
        }
        if (!roles.updateRole(view.name(), view.prefix(), args[2], view.color(), view.permissions())) {
            sender.sendMessage(Component.text("Could not update role " + view.name() + ".",
                    NamedTextColor.RED));
            return;
        }
        refreshDisplays();
        sender.sendMessage(Component.text("Prefix color for role " + view.name() + " set to "
                + args[2] + ".", NamedTextColor.GREEN));
    }

    private void handlePermission(CommandSender sender, String[] args, boolean add) {
        if (args.length != 3) {
            sender.sendMessage(Component.text("Usage: /role " + (add ? "addperm" : "removeperm")
                    + " <role> <permission>", NamedTextColor.RED));
            return;
        }
        RoleManager.RoleView view = roles.getRole(args[1]);
        if (view == null) {
            unknownRole(sender, args[1]);
            return;
        }
        String node = args[2].trim();
        if (node.isEmpty()) {
            sender.sendMessage(Component.text("Permission node cannot be blank.", NamedTextColor.RED));
            return;
        }
        List<String> permissions = new ArrayList<>(view.permissions());
        boolean changed;
        if (add) {
            changed = !permissions.contains(node);
            if (changed) {
                permissions.add(node);
            }
        } else {
            changed = permissions.remove(node);
        }
        if (!changed) {
            sender.sendMessage(Component.text("Role " + view.name() + (add ? " already has " : " does not have ")
                    + node + ".", NamedTextColor.WHITE));
            return;
        }
        if (!roles.updateRole(view.name(), view.prefix(), view.prefixColor(), view.color(), permissions)) {
            sender.sendMessage(Component.text("Could not update role " + view.name() + ".",
                    NamedTextColor.RED));
            return;
        }
        refreshDisplays();
        sender.sendMessage(Component.text("Role " + view.name() + (add ? " granted " : " lost ")
                + node + ".", NamedTextColor.GREEN));
    }

    private void handlePlayerRole(CommandSender sender, String[] args) {
        if (args.length > 2) {
            sendUsage(sender);
            return;
        }

        String name = args[0];
        Player online = Bukkit.getPlayerExact(name);
        OfflinePlayer target = online;
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(name);
        }
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }

        if (args.length == 1) {
            sender.sendMessage(Component.text(name + " has role " + roles.getRoleName(target.getUniqueId())
                    + ".", NamedTextColor.WHITE));
            return;
        }

        String requested = args[1].toLowerCase(Locale.ROOT);
        if (!roles.setRole(target.getUniqueId(), requested)) {
            unknownRole(sender, args[1]);
            return;
        }

        refreshDisplays();
        sender.sendMessage(Component.text("Role for " + name + " set to " + requested + ".",
                NamedTextColor.GREEN));
    }

    private void unknownRole(CommandSender sender, String role) {
        sender.sendMessage(Component.text("Unknown role " + role + ". Available: "
                + String.join(", ", roles.roleNames()), NamedTextColor.RED));
    }

    private void refreshDisplays() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            nicknames.apply(online);
            afk.refresh(online);
        }
        tablist.updateAll();
    }

    private static String joinArgs(String[] args, int start) {
        StringBuilder joined = new StringBuilder();
        for (int i = start; i < args.length; i++) {
            if (i > start) {
                joined.append(' ');
            }
            joined.append(args[i]);
        }
        return joined.toString();
    }

    private static Component brand(String text, NamedTextColor color) {
        return Component.text("c0ral", C0ralColors.BRAND).append(Component.text(text, color));
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text(
                "Usage: /role [manage|help|list|info|create|delete|setprefix|setcolor|setprefixcolor|addperm|removeperm]",
                NamedTextColor.RED));
        sender.sendMessage(Component.text("       /role <username> [role]", NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> suggestions = new ArrayList<>(SUBCOMMANDS);
            for (Player player : Bukkit.getOnlinePlayers()) {
                suggestions.add(player.getName());
            }
            suggestions.sort(String.CASE_INSENSITIVE_ORDER);
            return suggestions.stream()
                    .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .distinct()
                    .toList();
        }

        if (args.length == 2) {
            String subcommand = args[0].toLowerCase(Locale.ROOT);
            String prefix = args[1].toLowerCase(Locale.ROOT);
            if (subcommand.equals("list")) {
                return List.of();
            }
            if (subcommand.equals("info") || subcommand.equals("delete") || subcommand.equals("manage")
                    || subcommand.equals("gui") || subcommand.equals("edit")
                    || subcommand.equals("setprefix") || subcommand.equals("setcolor")
                    || subcommand.equals("setprefixcolor") || subcommand.equals("addperm")
                    || subcommand.equals("removeperm")) {
                return filterPrefix(roles.roleNames(), prefix);
            }
            return filterPrefix(roles.roleNames(), prefix);
        }

        if (args.length == 3) {
            String subcommand = args[0].toLowerCase(Locale.ROOT);
            String prefix = args[2].toLowerCase(Locale.ROOT);
            if (subcommand.equals("setcolor") || subcommand.equals("setprefixcolor")) {
                return filterPrefix(COLOR_SUGGESTIONS, prefix);
            }
            if (subcommand.equals("addperm")) {
                return filterPrefix(PERMISSION_SUGGESTIONS, prefix);
            }
            if (subcommand.equals("removeperm")) {
                RoleManager.RoleView view = roles.getRole(args[1]);
                return view == null ? List.of() : filterPrefix(view.permissions(), prefix);
            }
        }

        return List.of();
    }

    private static List<String> filterPrefix(List<String> values, String prefix) {
        return values.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix))
                .distinct()
                .toList();
    }
}

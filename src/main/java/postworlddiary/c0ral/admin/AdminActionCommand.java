package postworlddiary.c0ral.admin;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import postworlddiary.c0ral.roles.RoleManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * One command implementation for the AdminToolbox-style commands.
 */
public final class AdminActionCommand implements BasicCommand {

    public enum Action {
        ADMIN,
        TARGET,
        SPAWN,
        BACK,
        FORWARD,
        REVEAL,
        FULLBRIGHT,
        YELL,
        FREEZE,
        UNFREEZE
    }

    private final AdminManager admin;
    private final RoleManager roles;
    private final Action action;

    public AdminActionCommand(AdminManager admin, RoleManager roles, Action action) {
        this.admin = admin;
        this.roles = roles;
        this.action = action;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();

        if (!roles.hasPermission(sender, permissionNode())) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use this command.", NamedTextColor.RED));
            return;
        }

        Player player = sender instanceof Player p ? p : null;
        if (requiresPlayer() && player == null) {
            sender.sendMessage(Component.text("Only players can use this command.", NamedTextColor.RED));
            return;
        }

        switch (action) {
            case ADMIN -> {
                if (args.length != 0) {
                    sendUsage(sender, "/admin");
                    return;
                }
                admin.toggleAdmin(player);
            }
            case TARGET -> {
                Location target = resolveTarget(player, args);
                if (target == null) {
                    sendUsage(sender, "/target [player|x z|x y z|x y z world]");
                    return;
                }
                admin.enterAt(player, target, describeTarget(args, target));
            }
            case SPAWN -> {
                World world = args.length == 0 ? player.getWorld() : Bukkit.getWorld(args[0]);
                if (world == null) {
                    sender.sendMessage(Component.text("World not found.", NamedTextColor.RED));
                    return;
                }
                admin.enterAt(player, world.getSpawnLocation(), "the spawn of " + world.getName());
            }
            case BACK -> {
                if (!admin.back(player)) {
                    sender.sendMessage(Component.text("No previous teleport.", NamedTextColor.WHITE));
                }
            }
            case FORWARD -> {
                if (!admin.forward(player)) {
                    sender.sendMessage(Component.text("No next teleport.", NamedTextColor.WHITE));
                }
            }
            case REVEAL -> {
                if (!admin.reveal(player)) {
                    sender.sendMessage(Component.text("You are not in admin mode.", NamedTextColor.RED));
                }
            }
            case FULLBRIGHT -> {
                if (!admin.toggleFullbright(player)) {
                    sender.sendMessage(Component.text("You are not in admin mode.", NamedTextColor.RED));
                } else {
                    boolean enabled = admin.hasFullbright(player);
                    sender.sendMessage(Component.text(
                            "Fullbright " + (enabled ? "enabled." : "disabled."),
                            enabled ? NamedTextColor.GREEN : NamedTextColor.GRAY));
                }
            }
            case YELL -> handleYell(sender, args);
            case FREEZE -> handleFreeze(sender, args);
            case UNFREEZE -> handleUnfreeze(sender, args);
        }
    }

    private void handleYell(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sendUsage(sender, "/yell <player> <message>");
            return;
        }

        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }

        String message = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        admin.yell(target, message);
        sender.sendMessage(Component.text("Yelled at " + target.getName() + ".", NamedTextColor.GREEN));
        admin.notifyStaff(Component.text("[Admin] ", NamedTextColor.GRAY)
                .append(Component.text(sender.getName(), NamedTextColor.WHITE))
                .append(Component.text(" yelled at " + target.getName() + ".", NamedTextColor.WHITE)));
    }

    private void handleFreeze(CommandSender sender, String[] args) {
        if (args.length != 1) {
            sendUsage(sender, "/freeze <player>");
            return;
        }

        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }

        if (!admin.freeze(target)) {
            sender.sendMessage(Component.text(target.getName() + " is already frozen.", NamedTextColor.RED));
            return;
        }

        sender.sendMessage(Component.text("Froze " + target.getName() + ".", NamedTextColor.GREEN));
        admin.notifyStaff(Component.text("[Admin] ", NamedTextColor.GRAY)
                .append(Component.text(sender.getName(), NamedTextColor.WHITE))
                .append(Component.text(" froze " + target.getName() + ".", NamedTextColor.WHITE)));
    }

    private void handleUnfreeze(CommandSender sender, String[] args) {
        if (args.length != 1) {
            sendUsage(sender, "/unfreeze <player>");
            return;
        }

        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }

        if (!admin.unfreeze(target)) {
            sender.sendMessage(Component.text(target.getName() + " is not frozen.", NamedTextColor.RED));
            return;
        }

        sender.sendMessage(Component.text("Unfroze " + target.getName() + ".", NamedTextColor.GREEN));
        admin.notifyStaff(Component.text("[Admin] ", NamedTextColor.GRAY)
                .append(Component.text(sender.getName(), NamedTextColor.WHITE))
                .append(Component.text(" unfroze " + target.getName() + ".", NamedTextColor.WHITE)));
    }

    private Location resolveTarget(Player player, String[] args) {
        if (args.length == 0) {
            return player.getLocation();
        }

        if (args.length == 1) {
            Player target = Bukkit.getPlayerExact(args[0]);
            return target == null ? null : target.getLocation().clone();
        }

        if (args.length == 2) {
            Double x = parseDouble(args[0]);
            Double z = parseDouble(args[1]);
            return x == null || z == null ? null : highest(player.getWorld(), x, z);
        }

        if (args.length == 3) {
            Double first = parseDouble(args[0]);
            Double second = parseDouble(args[1]);
            Double third = parseDouble(args[2]);
            if (first != null && second != null && third != null) {
                return new Location(player.getWorld(), first, second, third);
            }

            World world = Bukkit.getWorld(args[2]);
            if (world != null && first != null && second != null) {
                return highest(world, first, second);
            }
            return null;
        }

        if (args.length == 4) {
            Double x = parseDouble(args[0]);
            Double y = parseDouble(args[1]);
            Double z = parseDouble(args[2]);
            World world = Bukkit.getWorld(args[3]);
            if (x == null || y == null || z == null || world == null) {
                return null;
            }
            return new Location(world, x, y, z);
        }

        return null;
    }

    private Location highest(World world, double x, double z) {
        Block block = world.getHighestBlockAt(
                (int) Math.floor(x),
                (int) Math.floor(z),
                HeightMap.MOTION_BLOCKING);
        return new Location(world, x, block.getY() + 1.0, z);
    }

    private String describeTarget(String[] args, Location target) {
        if (args.length == 1 && Bukkit.getPlayerExact(args[0]) != null) {
            return "player " + args[0];
        }
        return "coordinates in " + target.getWorld().getName();
    }

    private Double parseDouble(String value) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private boolean requiresPlayer() {
        return switch (action) {
            case YELL, FREEZE, UNFREEZE -> false;
            default -> true;
        };
    }

    private String permissionNode() {
        return switch (action) {
            case YELL -> "c0ral.admin.yell";
            case FREEZE, UNFREEZE -> "c0ral.admin.freeze";
            default -> "c0ral.admin.spectate";
        };
    }

    private void sendUsage(CommandSender sender, String usage) {
        sender.sendMessage(Component.text("Usage: " + usage, NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }

        String prefix = args[0].toLowerCase(Locale.ROOT);

        if (action == Action.SPAWN) {
            List<String> worlds = new ArrayList<>();
            for (World world : Bukkit.getWorlds()) {
                worlds.add(world.getName());
            }
            return filter(worlds, prefix);
        }

        if (action == Action.TARGET || action == Action.YELL
                || action == Action.FREEZE || action == Action.UNFREEZE) {
            List<String> names = new ArrayList<>();
            for (Player online : Bukkit.getOnlinePlayers()) {
                names.add(online.getName());
            }
            return filter(names, prefix);
        }

        return List.of();
    }

    private List<String> filter(List<String> values, String prefix) {
        return values.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix))
                .toList();
    }
}

package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.message.MessageManager;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /msg &lt;player&gt; &lt;message&gt; sends a private message. Aliases: /tell, /whisper, /w.
 */
public final class MsgCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.msg";

    private final C0ralPlugin plugin;
    private final MessageManager messages;
    private final RoleManager roles;

    public MsgCommand(C0ralPlugin plugin, MessageManager messages, RoleManager roles) {
        this.plugin = plugin;
        this.messages = messages;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /msg.", NamedTextColor.RED));
            return;
        }

        if (args.length < 2) {
            sender.sendMessage(Component.text(
                    "Usage: /msg <player> <message>", NamedTextColor.RED));
            return;
        }

        Player target = findOnline(args[0]);
        if (target == null) {
            sender.sendMessage(Component.text(args[0] + " is not online. Use /mail "
                    + args[0] + " <message> to send mail.", NamedTextColor.RED));
            return;
        }
        if (sender instanceof Player player && player.getUniqueId().equals(target.getUniqueId())) {
            sender.sendMessage(Component.text("You cannot message yourself.", NamedTextColor.RED));
            return;
        }

        String message = joinArgs(args, 1);
        if (message.isBlank()) {
            sender.sendMessage(Component.text(
                    "Usage: /msg <player> <message>", NamedTextColor.RED));
            return;
        }
        int max = Math.max(1, plugin.getConfig().getInt("messages.max-length", 256));
        if (message.length() > max) {
            sender.sendMessage(Component.text(
                    "That message is too long (maximum " + max + " characters).", NamedTextColor.RED));
            return;
        }

        messages.send(sender, target, message);
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length != 1 || !roles.hasPermission(source.getSender(), PERMISSION)) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    static Player findOnline(String name) {
        Player exact = Bukkit.getPlayerExact(name);
        if (exact != null) {
            return exact;
        }
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().equalsIgnoreCase(name)) {
                return online;
            }
        }
        return null;
    }

    static String joinArgs(String[] args, int start) {
        if (start >= args.length) {
            return "";
        }
        StringBuilder builder = new StringBuilder(args[start]);
        for (int i = start + 1; i < args.length; i++) {
            builder.append(' ').append(args[i]);
        }
        return builder.toString().trim();
    }
}

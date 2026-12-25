package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /help routes c0ral topics and commands to c0ral's detailed help pages for players, console,
 * and RCON. Anything else falls back to the vanilla help command.
 */
public final class HelpCommand implements BasicCommand {

    private final RoleManager roles;

    public HelpCommand(RoleManager roles) {
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        boolean visitorModeEnabled = roles.isVisitorModeEnabled();

        if (args.length >= 1) {
            String topic = args[0].toLowerCase(Locale.ROOT);
            if (topic.equals("c0ral") || topic.equals("coral")) {
                int page = 1;
                if (args.length >= 2) {
                    page = parsePage(args[1]);
                    if (page <= 0) {
                        fallback(sender, args);
                        return;
                    }
                }
                if (sender instanceof Player || args.length >= 2) {
                    sender.sendMessage(C0ralHelp.component(visitorModeEnabled, page));
                } else {
                    int pageCount = C0ralHelp.pageCount(visitorModeEnabled);
                    for (int current = 1; current <= pageCount; current++) {
                        sender.sendMessage(C0ralHelp.component(visitorModeEnabled, current));
                    }
                }
                return;
            }

            Component page = C0ralHelp.helpForTopic(topic, visitorModeEnabled);
            if (page != null) {
                sender.sendMessage(page);
                return;
            }
        }

        fallback(sender, args);
    }

    private static void fallback(CommandSender sender, String[] args) {
        StringBuilder command = new StringBuilder("minecraft:help");
        if (args.length > 0) {
            for (String arg : args) {
                command.append(' ').append(arg);
            }
        }
        Bukkit.dispatchCommand(sender, command.toString());
    }

    private static int parsePage(String value) {
        try {
            int page = Integer.parseInt(value);
            return page < 1 ? -1 : page;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> topics = new ArrayList<>(C0ralHelp.topicNames());
        topics.addAll(List.of("c0ral", "coral", "role", "roles", "moderation", "mod"));
        return topics.stream()
                .distinct()
                .filter(value -> value.startsWith(prefix))
                .sorted()
                .toList();
    }
}

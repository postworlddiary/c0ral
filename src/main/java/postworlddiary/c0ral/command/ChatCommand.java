package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /chat clear — alias-style subcommand for /amnesia.
 */
public final class ChatCommand implements BasicCommand {

    private final AmnesiaCommand amnesia;

    public ChatCommand(AmnesiaCommand amnesia) {
        this.amnesia = amnesia;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("clear")) {
            amnesia.clear(source.getSender());
            return;
        }

        source.getSender().sendMessage(Component.text("Usage: /chat clear", NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            if ("clear".startsWith(prefix)) {
                return List.of("clear");
            }
        }
        return List.of();
    }
}

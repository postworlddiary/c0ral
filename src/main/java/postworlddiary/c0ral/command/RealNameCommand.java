package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.text.LegacyText;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * /realname &lt;nickname&gt; shows the real IGN behind a nickname, linked to NameMC.
 */
public final class RealNameCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.realname";

    private final NicknameManager nicknames;
    private final RoleManager roles;

    public RealNameCommand(NicknameManager nicknames, RoleManager roles) {
        this.nicknames = nicknames;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();

        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /realname.", NamedTextColor.RED));
            return;
        }

        if (args.length != 1) {
            sender.sendMessage(Component.text("Usage: /realname <nickname>", NamedTextColor.RED));
            return;
        }

        String nickname = args[0];
        UUID owner = nicknames.findByNickname(nickname);
        if (owner == null) {
            sender.sendMessage(Component.text(
                    "No player found with nickname " + nickname + ".", NamedTextColor.RED));
            return;
        }

        String realName = nicknames.realName(owner);
        String url = "https://namemc.com/" + realName + "/";
        Component linkedName = Component.text(realName, NamedTextColor.GRAY)
                .decorate(TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.openUrl(url))
                .hoverEvent(HoverEvent.showText(
                        Component.text("Click to open: " + url, NamedTextColor.GRAY)));

        sender.sendMessage(Component.empty()
                .append(linkedName)
                .append(Component.text("'s nickname is set as: ", NamedTextColor.GRAY))
                .append(LegacyText.parse(nicknames.getNickname(owner))
                        .colorIfAbsent(NamedTextColor.WHITE)));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (!roles.hasPermission(source.getSender(), PERMISSION)) {
            return List.of();
        }
        if (args.length == 1) {
            return nicknames.suggestions(args[0]);
        }
        return List.of();
    }
}

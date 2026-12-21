package postworlddiary.c0ral.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

/**
 * Shared c0ral command help page, ordered with player commands before admin commands.
 */
public final class C0ralHelp {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final String MARKUP = """
            <#FF8559>c0ral</#FF8559> <gray>commands</gray>
            <dark_gray>----------------------------------------</dark_gray>
            <gold>Player</gold>
              <yellow>/about</yellow> <dark_gray>-</dark_gray> <gray>Version, uptime, and updates</gray>
              <yellow>/c0ral</yellow> <dark_gray>-</dark_gray> <gray>Show this help page (alias: /coral)</gray>
              <yellow>/tps</yellow> <dark_gray>-</dark_gray> <gray>Show server TPS</gray>
              <yellow>/afk [reason]</yellow> <dark_gray>-</dark_gray> <gray>Toggle AFK status</gray>
              <yellow>/name set|remove [nickname]</yellow> <dark_gray>-</dark_gray> <gray>Manage your nickname</gray>
              <yellow>/realname [nickname]</yellow> <dark_gray>-</dark_gray> <gray>Real IGN behind a nickname</gray>
              <yellow>/seen [player]</yellow> <dark_gray>-</dark_gray> <gray>Role, visitor state, and timestamps</gray>
              <yellow>/profile [user|setup|clear]</yellow> <dark_gray>-</dark_gray> <gray>View or edit profiles</gray>

            <dark_gray>----------------------------------------</dark_gray>
            <gold>Admin - Players</gold>
              <yellow>/visitor [user] [on|off]</yellow> <dark_gray>-</dark_gray> <gray>Toggle visitor mode</gray>
              <yellow>/visitor list</yellow> <dark_gray>-</dark_gray> <gray>List current visitors</gray>
              <yellow>/role [user] [role]</yellow> <dark_gray>-</dark_gray> <gray>Show or set a player's role</gray>
              <yellow>/role list</yellow> <dark_gray>-</dark_gray> <gray>List configured roles</gray>
              <yellow>/freeze|unfreeze [player]</yellow> <dark_gray>-</dark_gray> <gray>Freeze or unfreeze a player</gray>
              <yellow>/yell [player] [message]</yellow> <dark_gray>-</dark_gray> <gray>Show a title to a player</gray>
              <yellow>/amnesia</yellow> <dark_gray>-</dark_gray> <gray>Clear chat for everyone</gray>
              <yellow>/monitor</yellow> <dark_gray>-</dark_gray> <gray>Toggle chest monitoring alerts</gray>

            <dark_gray>----------------------------------------</dark_gray>
            <gold>Admin - Tools</gold>
              <yellow>/admin</yellow> <dark_gray>-</dark_gray> <gray>Enter or leave admin mode</gray>
              <yellow>/target [player|x y z]</yellow> <dark_gray>-</dark_gray> <gray>Teleport in admin mode</gray>
              <yellow>/spawn</yellow> <dark_gray>-</dark_gray> <gray>Admin mode at the world spawn</gray>
              <yellow>/back|forward</yellow> <dark_gray>-</dark_gray> <gray>Admin teleport history</gray>
              <yellow>/reveal</yellow> <dark_gray>-</dark_gray> <gray>Reveal yourself in admin mode</gray>
              <yellow>/fullbright</yellow> <dark_gray>-</dark_gray> <gray>Toggle night vision</gray>

            <dark_gray>----------------------------------------</dark_gray>
            <gold>Server</gold>
              <yellow>/backup [create|list]</yellow> <dark_gray>-</dark_gray> <gray>Create or list backups</gray>
              <yellow>/c0ral update</yellow> <dark_gray>-</dark_gray> <gray>Download, verify, and install the latest jar</gray>

            <dark_gray>----------------------------------------</dark_gray>
            <gray>Use </gray><gold>/c0ral</gold><gray> or </gray><gold>/help c0ral</gold><gray> to show this page.</gray>""";

    private C0ralHelp() {
    }

    public static Component component() {
        return MINI_MESSAGE.deserialize(MARKUP);
    }
}

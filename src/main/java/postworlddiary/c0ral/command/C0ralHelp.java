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
              <yellow>/pvp</yellow> <dark_gray>-</dark_gray> <gray>Toggle harmless player PvP on or off</gray>
              <yellow>/name set|remove [nickname]</yellow> <dark_gray>-</dark_gray> <gray>Manage your nickname</gray>
              <yellow>/realname [nickname]</yellow> <dark_gray>-</dark_gray> <gray>Real IGN behind a nickname</gray>
              <yellow>/seen [player]</yellow> <dark_gray>-</dark_gray> <gray>Role, visitor state, and timestamps</gray>
              <yellow>/profile [user|setup|clear]</yellow> <dark_gray>-</dark_gray> <gray>View or edit profiles</gray>
              <yellow>/locker (or /l)</yellow> <dark_gray>-</dark_gray> <gray>Toggle locker mode for right-clicking containers</gray>
              <yellow>/locker add|remove [player]</yellow> <dark_gray>-</dark_gray> <gray>Manage who can open your locked containers</gray>
              <yellow>/map</yellow> <dark_gray>-</dark_gray> <gray>Open the BlueMap or Dynmap link when configured</gray>
              <yellow>/discord [status|disable|enable]</yellow> <dark_gray>-</dark_gray> <gray>Hide your messages from Discord or check status</gray>

            <dark_gray>----------------------------------------</dark_gray>
            <gold>Admin - Players</gold>
              <yellow>/visitor [user] [on|off]</yellow> <dark_gray>-</dark_gray> <gray>Toggle visitor mode</gray>
              <yellow>/visitor list</yellow> <dark_gray>-</dark_gray> <gray>List current visitors</gray>
              <yellow>/gate open|close</yellow> <dark_gray>-</dark_gray> <gray>Turn whitelist off (open) or on (close)</gray>
              <yellow>/role [user] [role]</yellow> <dark_gray>-</dark_gray> <gray>Show or set a player's role</gray>
              <yellow>/role manage</yellow> <dark_gray>-</dark_gray> <gray>Open the dialog role manager</gray>
              <yellow>/role help</yellow> <dark_gray>-</dark_gray> <gray>Show PEX-style role commands</gray>
              <yellow>/freeze|unfreeze [player]</yellow> <dark_gray>-</dark_gray> <gray>Freeze or unfreeze a player</gray>
              <yellow>/yell [player] [message]</yellow> <dark_gray>-</dark_gray> <gray>Show a title to a player</gray>
              <yellow>/amnesia</yellow> <dark_gray>-</dark_gray> <gray>Clear chat for everyone</gray>
              <yellow>/monitor</yellow> <dark_gray>-</dark_gray> <gray>Toggle chest monitoring alerts</gray>

            <dark_gray>----------------------------------------</dark_gray>
            <gold>Admin - Moderation</gold>
              <yellow>/ban [player] [duration|permanent] [reason]</yellow> <dark_gray>-</dark_gray> <gray>Ban permanently or for 1d1hr2m, 7d, 5yr, etc.</gray>
              <yellow>/ipban [player] [duration|permanent] [reason]</yellow> <dark_gray>-</dark_gray> <gray>Ban the player and their known IP addresses</gray>
              <yellow>/unban [player]</yellow> <dark_gray>-</dark_gray> <gray>Unban a player (alias: /pardon)</gray>
              <yellow>/kick [player] [reason]</yellow> <dark_gray>-</dark_gray> <gray>Kick a player</gray>
              <yellow>/mute|unmute [player] [duration] [reason]</yellow> <dark_gray>-</dark_gray> <gray>Mute or unmute a player</gray>
              <yellow>/warn [player] [duration|permanent] [reason]</yellow> <dark_gray>-</dark_gray> <gray>Warn a player (30 day expiry by default)</gray>
              <yellow>/history [player]</yellow> <dark_gray>-</dark_gray> <gray>Profile, moderation history, last IP, aliases, and alts</gray>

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
              <yellow>/map setup</yellow> <dark_gray>-</dark_gray> <gray>Set the map website link in a form</gray>
              <yellow>/discord configure</yellow> <dark_gray>-</dark_gray> <gray>Open the Discord bot setup dialog</gray>
              <yellow>/stop [warn [duration]|cancel]</yellow> <dark_gray>-</dark_gray> <gray>Stop immediately or warn players before shutdown</gray>
              <yellow>/backup [create|list|setup]</yellow> <dark_gray>-</dark_gray> <gray>Create/list backups or open backup setup</gray>
              <yellow>/c0ral setup</yellow> <dark_gray>-</dark_gray> <gray>Open the setup dialog wizard</gray>
              <yellow>/c0ral update</yellow> <dark_gray>-</dark_gray> <gray>Download, verify, and install the latest jar</gray>

            <dark_gray>----------------------------------------</dark_gray>
            <gray>Use </gray><gold>/c0ral</gold><gray> or </gray><gold>/help c0ral</gold><gray> to show this page.</gray>""";

    private static final String VISITOR_HELP_BLOCK =
            "  <yellow>/visitor [user] [on|off]</yellow> <dark_gray>-</dark_gray> <gray>Toggle visitor mode</gray>\n"
            + "  <yellow>/visitor list</yellow> <dark_gray>-</dark_gray> <gray>List current visitors</gray>\n"
            + "  <yellow>/gate open|close</yellow> <dark_gray>-</dark_gray> <gray>Turn whitelist off (open) or on (close)</gray>\n";

    private static final String ROLE_MARKUP = """
            <#FF8559>c0ral</#FF8559> <white>role commands</white>
            <dark_gray>----------------------------------------</dark_gray>
            <yellow>/role [user] [role]</yellow> <dark_gray>-</dark_gray> <white>Show or set a player's role</white>
            <yellow>/role manage [role]</yellow> <dark_gray>-</dark_gray> <white>Open the dialog role manager</white>
            <gray>PEX-style commands:</gray>
              <yellow>/role list</yellow> <dark_gray>-</dark_gray> <white>List configured roles</white>
              <yellow>/role info [role]</yellow> <dark_gray>-</dark_gray> <white>Show a role's prefix, colors, and permissions</white>
              <yellow>/role create [role]</yellow> <dark_gray>-</dark_gray> <white>Create a role with the default permissions</white>
              <yellow>/role delete [role]</yellow> <dark_gray>-</dark_gray> <white>Delete a role (default and admin are protected)</white>
              <yellow>/role setprefix [role] [prefix|none]</yellow> <dark_gray>-</dark_gray> <white>Set or clear a role prefix</white>
              <yellow>/role setcolor [role] [color]</yellow> <dark_gray>-</dark_gray> <white>Set a role's name color</white>
              <yellow>/role setprefixcolor [role] [color]</yellow> <dark_gray>-</dark_gray> <white>Set a role's prefix color</white>
              <yellow>/role addperm [role] [permission]</yellow> <dark_gray>-</dark_gray> <white>Add a permission node to a role</white>
              <yellow>/role removeperm [role] [permission]</yellow> <dark_gray>-</dark_gray> <white>Remove a permission node from a role</white>
            <gray>Colors accept named colors or hex codes like #FF8559.</gray>""";

    private static final String MODERATION_MARKUP = """
            <#FF8559>c0ral</#FF8559> <white>moderation</white>
            <dark_gray>----------------------------------------</dark_gray>
            <yellow>/ban [player] [duration|permanent] [reason]</yellow> <dark_gray>-</dark_gray> <white>Ban permanently or for 1d1hr2m, 7d, 5yr, etc.</white>
            <yellow>/ipban [player] [duration|permanent] [reason]</yellow> <dark_gray>-</dark_gray> <white>Ban the player and their known IP addresses</white>
            <yellow>/unban [player]</yellow> <dark_gray>-</dark_gray> <white>Unban a player (alias: /pardon)</white>
            <yellow>/kick [player] [reason]</yellow> <dark_gray>-</dark_gray> <white>Kick a player</white>
            <yellow>/mute [player] [duration] [reason]</yellow> <dark_gray>-</dark_gray> <white>Mute a player (no duration is permanent)</white>
            <yellow>/unmute [player]</yellow> <dark_gray>-</dark_gray> <white>Unmute a player</white>
            <yellow>/warn [player] [duration|permanent] [reason]</yellow> <dark_gray>-</dark_gray> <white>Warn a player (30 day expiry by default)</white>
            <yellow>/history [player]</yellow> <dark_gray>-</dark_gray> <white>Profile, moderation history, last IP, aliases, and alts</white>
            <gray>Durations combine units: 1d, 1hr, 2min, 5yr, 300d, 5yr300d2hr2min.</gray>""";

    private static final String VISITOR_MARKUP = """
            <#FF8559>c0ral</#FF8559> <white>visitor mode</white>
            <dark_gray>----------------------------------------</dark_gray>
            <yellow>/visitor [user] [on|off]</yellow> <dark_gray>-</dark_gray> <white>Toggle visitor mode</white>
            <yellow>/visitor list</yellow> <dark_gray>-</dark_gray> <white>List current visitors</white>
            <yellow>/gate open</yellow> <dark_gray>-</dark_gray> <white>Turn whitelist off so new players can join as visitors</white>
            <yellow>/gate close</yellow> <dark_gray>-</dark_gray> <white>Turn whitelist on; visitors stay whitelisted</white>
            <gray>Visitors are automatically added to the whitelist file when they join or are put in visitor mode.</gray>""";

    private C0ralHelp() {
    }

    public static Component component() {
        return component(true);
    }

    public static Component component(boolean visitorModeEnabled) {
        String markup = visitorModeEnabled ? MARKUP : MARKUP.replace(VISITOR_HELP_BLOCK, "");
        return MINI_MESSAGE.deserialize(markup);
    }

    public static Component roleComponent() {
        return MINI_MESSAGE.deserialize(ROLE_MARKUP);
    }

    public static Component visitorComponent() {
        return MINI_MESSAGE.deserialize(VISITOR_MARKUP);
    }

    public static Component moderationComponent() {
        return MINI_MESSAGE.deserialize(MODERATION_MARKUP);
    }
}

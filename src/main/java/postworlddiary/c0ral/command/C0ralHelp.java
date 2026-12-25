package postworlddiary.c0ral.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import postworlddiary.c0ral.C0ralColors;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Shared c0ral command help pages. The main page lists commands in categories, and
 * /help &lt;command&gt; shows a detailed page with usage, permissions, notes, and clickable examples.
 */
public final class C0ralHelp {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final String SEPARATOR = "<dark_gray>----------------------------------------</dark_gray>";

    private static final List<String> PLAYER_PAGE_ONE = List.of(
            "  <white>/about</white> <dark_gray>-</dark_gray> <gray>Version, uptime, and updates</gray>",
            "  <white>/c0ral</white> <dark_gray>-</dark_gray> <gray>Show the help page (alias: /coral)</gray>",
            "  <white>/tps</white> <dark_gray>-</dark_gray> <gray>Show server TPS</gray>",
            "  <white>/afk [reason]</white> <dark_gray>-</dark_gray> <gray>Toggle AFK (auto AFK: /afk auto [on|off])</gray>",
            "  <white>/pvp</white> <dark_gray>-</dark_gray> <gray>Toggle harmless PvP on or off</gray>",
            "  <white>/name set|remove [nickname]</white> <dark_gray>-</dark_gray> <gray>Manage your nickname</gray>",
            "  <white>/realname [nickname]</white> <dark_gray>-</dark_gray> <gray>Real IGN behind a nickname</gray>",
            "  <white>/seen [player]</white> <dark_gray>-</dark_gray> <gray>Role, visitor state, and timestamps</gray>");

    private static final List<String> PLAYER_PAGE_TWO = List.of(
            "  <white>/profile [user|setup|clear]</white> <dark_gray>-</dark_gray> <gray>View or edit profiles</gray>",
            "  <white>/msg [player] [message]</white> <dark_gray>-</dark_gray> <gray>Private message (aliases: /tell, /whisper, /w)</gray>",
            "  <white>/r [message]</white> <dark_gray>-</dark_gray> <gray>Reply to the last message (alias: /reply)</gray>",
            "  <white>/mail [read|clear|player message]</white> <dark_gray>-</dark_gray> <gray>Send mail or read your inbox</gray>",
            "  <white>/dnd [on|off]</white> <dark_gray>-</dark_gray> <gray>Toggle do not disturb for staff notifications</gray>",
            "  <white>/locker (or /l)</white> <dark_gray>-</dark_gray> <gray>Toggle locker mode for right-clicking containers</gray>",
            "  <white>/locker allow|remove [player]</white> <dark_gray>-</dark_gray> <gray>Manage who can open your locked containers</gray>",
            "  <white>/discord [status|disable|enable]</white> <dark_gray>-</dark_gray> <gray>Hide your messages from Discord or check status</gray>");

    private static final List<String> ADMIN_PLAYERS_PAGE_TWO = List.of(
            "  <white>/role help</white> <dark_gray>-</dark_gray> <gray>Show PEX-style role commands</gray>",
            "  <white>/freeze|unfreeze [player]</white> <dark_gray>-</dark_gray> <gray>Freeze or unfreeze a player</gray>",
            "  <white>/yell [player] [message]</white> <dark_gray>-</dark_gray> <gray>Show a title to a player</gray>",
            "  <white>/amnesia</white> <dark_gray>-</dark_gray> <gray>Clear chat for everyone</gray>",
            "  <white>/monitor</white> <dark_gray>-</dark_gray> <gray>Toggle chest monitoring alerts</gray>");

    private static final List<String> ADMIN_MODERATION_PAGE = List.of(
            "  <white>/ban [player] [duration|permanent] [reason]</white> <dark_gray>-</dark_gray> <gray>Ban permanently or for 1d1hr2m, 7d, 5yr, etc.</gray>",
            "  <white>/ipban [player] [duration|permanent] [reason]</white> <dark_gray>-</dark_gray> <gray>Ban the player and their known IP addresses</gray>",
            "  <white>/unban [player]</white> <dark_gray>-</dark_gray> <gray>Unban a player (alias: /pardon)</gray>",
            "  <white>/kick [player] [reason]</white> <dark_gray>-</dark_gray> <gray>Kick a player</gray>",
            "  <white>/mute|unmute [player] [duration] [reason]</white> <dark_gray>-</dark_gray> <gray>Mute or unmute a player</gray>",
            "  <white>/warn [player] [duration|permanent] [reason]</white> <dark_gray>-</dark_gray> <gray>Warn a player (30 day expiry by default)</gray>",
            "  <white>/history [player]</white> <dark_gray>-</dark_gray> <gray>Profile, moderation history, last IP, aliases, and alts</gray>");

    private static final List<String> ADMIN_TOOLS_PAGE = List.of(
            "  <white>/admin</white> <dark_gray>-</dark_gray> <gray>Enter or leave admin mode</gray>",
            "  <white>/target [player|x y z]</white> <dark_gray>-</dark_gray> <gray>Teleport in admin mode</gray>",
            "  <white>/spawn</white> <dark_gray>-</dark_gray> <gray>Admin mode at the world spawn</gray>",
            "  <white>/back|forward</white> <dark_gray>-</dark_gray> <gray>Admin teleport history</gray>",
            "  <white>/reveal</white> <dark_gray>-</dark_gray> <gray>Reveal yourself in admin mode</gray>",
            "  <white>/fullbright</white> <dark_gray>-</dark_gray> <gray>Toggle night vision</gray>");

    private static final List<String> SERVER_PAGE = List.of(
            "  <white>/discord configure|silence</white> <dark_gray>-</dark_gray> <gray>Configure Discord or silence and reconnect the bot</gray>",
            "  <white>/stop [warn [duration]|cancel]</white> <dark_gray>-</dark_gray> <gray>Stop immediately or warn players before shutdown</gray>",
            "  <white>/backup [create|list|setup]</white> <dark_gray>-</dark_gray> <gray>Create/list backups or open backup setup</gray>",
            "  <white>/c0ral setup</white> <dark_gray>-</dark_gray> <gray>Open the setup dialog wizard</gray>",
            "  <white>/c0ral update</white> <dark_gray>-</dark_gray> <gray>Download, verify, and install the latest jar</gray>");

    private static final String ROLE_MARKUP = """
            <#FF8559>c0ral</#FF8559> <white>role commands</white>
            <dark_gray>----------------------------------------</dark_gray>
            <white>/role [user] [role]</white> <dark_gray>-</dark_gray> <white>Show or set a player's role</white>
            <white>/role manage [role]</white> <dark_gray>-</dark_gray> <white>Open the dialog role manager</white>
            <gray>PEX-style commands:</gray>
              <white>/role list</white> <dark_gray>-</dark_gray> <white>List configured roles</white>
              <white>/role info [role]</white> <dark_gray>-</dark_gray> <white>Show a role's prefix, colors, and permissions</white>
              <white>/role create [role]</white> <dark_gray>-</dark_gray> <white>Create a role with the default permissions</white>
              <white>/role delete [role]</white> <dark_gray>-</dark_gray> <white>Delete a role (default and admin are protected)</white>
              <white>/role setprefix [role] [prefix|none]</white> <dark_gray>-</dark_gray> <white>Set or clear a role prefix</white>
              <white>/role setcolor [role] [color]</white> <dark_gray>-</dark_gray> <white>Set a role's name color</white>
              <white>/role setprefixcolor [role] [color]</white> <dark_gray>-</dark_gray> <white>Set a role's prefix color</white>
              <white>/role addperm [role] [permission]</white> <dark_gray>-</dark_gray> <white>Add a permission node to a role</white>
              <white>/role removeperm [role] [permission]</white> <dark_gray>-</dark_gray> <white>Remove a permission node from a role</white>
            <gray>Colors accept named colors or hex codes like #FF8559. Legacy color codes like &4&l work in prefixes and nicknames.</gray>
            <gray>Examples:</gray>
              <white>/role Steve admin</white>
              <white>/role manage</white>
              <white>/role create moderator</white>
              <white>/role setprefix moderator [Mod]</white>
              <white>/role setcolor moderator #55FF55</white>
              <white>/role setprefixcolor moderator aqua</white>
              <white>/role addperm moderator c0ral.visitor</white>
              <white>/role removeperm moderator c0ral.tps</white>""";

    private static final String MODERATION_MARKUP = """
            <#FF8559>c0ral</#FF8559> <white>moderation</white>
            <dark_gray>----------------------------------------</dark_gray>
            <white>/ban [player] [duration|permanent] [reason]</white> <dark_gray>-</dark_gray> <white>Ban permanently or for 1d1hr2m, 7d, 5yr, etc.</white>
            <white>/ipban [player] [duration|permanent] [reason]</white> <dark_gray>-</dark_gray> <white>Ban the player and their known IP addresses</white>
            <white>/unban [player]</white> <dark_gray>-</dark_gray> <white>Unban a player (alias: /pardon)</white>
            <white>/kick [player] [reason]</white> <dark_gray>-</dark_gray> <white>Kick a player</white>
            <white>/mute [player] [duration] [reason]</white> <dark_gray>-</dark_gray> <white>Mute a player (no duration is permanent)</white>
            <white>/unmute [player]</white> <dark_gray>-</dark_gray> <white>Unmute a player</white>
            <white>/warn [player] [duration|permanent] [reason]</white> <dark_gray>-</dark_gray> <white>Warn a player (30 day expiry by default)</white>
            <white>/history [player]</white> <dark_gray>-</dark_gray> <white>Profile, moderation history, last IP, aliases, and alts</white>
            <gray>Durations combine units: 1d, 1hr, 2min, 5yr, 300d, 5yr300d2hr2min.</gray>
            <gray>Examples:</gray>
              <white>/ban Steve 1d1hr2m Griefing</white>
              <white>/ban Steve 5yr Severe grief</white>
              <white>/ban Steve</white>
              <white>/ipban Steve 30d Ban evasion</white>
              <white>/mute Steve 2hr Spamming</white>
              <white>/warn Steve 7d Warning reason</white>
              <white>/history Steve</white>""";

    private static final String VISITOR_MARKUP = """
            <#FF8559>c0ral</#FF8559> <white>visitor mode</white>
            <dark_gray>----------------------------------------</dark_gray>
            <white>/visitor [user] [on|off]</white> <dark_gray>-</dark_gray> <white>Toggle visitor mode</white>
            <white>/visitor list</white> <dark_gray>-</dark_gray> <white>List current visitors</white>
            <white>/gate open</white> <dark_gray>-</dark_gray> <white>Turn whitelist off so new players can join as visitors</white>
            <white>/gate close</white> <dark_gray>-</dark_gray> <white>Turn whitelist on; visitors stay whitelisted</white>
            <gray>Visitors are automatically added to the whitelist file when they join or are put in visitor mode.</gray>
            <gray>Examples:</gray>
              <white>/visitor Steve off</white>
              <white>/visitor Steve on</white>
              <white>/visitor list</white>
              <white>/gate open</white>
              <white>/gate close</white>""";

    private static final Map<String, HelpEntry> COMMANDS = new LinkedHashMap<>();

    static {
        registerCommands();
    }

    private C0ralHelp() {
    }

    public static Component component() {
        return component(true, 1);
    }

    public static Component component(boolean visitorModeEnabled) {
        return component(visitorModeEnabled, 1);
    }

    public static Component component(boolean visitorModeEnabled, int pageNumber) {
        List<HelpPage> pages = pages(visitorModeEnabled);
        int page = Math.max(1, Math.min(pageNumber, pages.size()));
        HelpPage selected = pages.get(page - 1);
        StringBuilder markup = new StringBuilder();
        markup.append("<#FF8559>c0ral</#FF8559> <gray>commands</gray> <dark_gray>-</dark_gray> <white>")
                .append(selected.title()).append("</white>\n")
                .append(SEPARATOR).append('\n');
        for (String line : selected.lines()) {
            markup.append(line).append('\n');
        }
        markup.append(SEPARATOR).append('\n').append(navigation(page, pages.size()));
        return MINI_MESSAGE.deserialize(markup.toString());
    }

    public static int pageCount(boolean visitorModeEnabled) {
        return pages(visitorModeEnabled).size();
    }

    private record HelpPage(String title, List<String> lines) {
    }

    private static List<HelpPage> pages(boolean visitorModeEnabled) {
        List<String> adminPlayersOne = new ArrayList<>();
        if (visitorModeEnabled) {
            adminPlayersOne.add("  <white>/visitor [user] [on|off]</white> <dark_gray>-</dark_gray> <gray>Toggle visitor mode</gray>");
            adminPlayersOne.add("  <white>/visitor list</white> <dark_gray>-</dark_gray> <gray>List current visitors</gray>");
            adminPlayersOne.add("  <white>/gate open|close</white> <dark_gray>-</dark_gray> <gray>Turn whitelist off (open) or on (close)</gray>");
        }
        adminPlayersOne.add("  <white>/role [user] [role]</white> <dark_gray>-</dark_gray> <gray>Show or set a player's role</gray>");
        adminPlayersOne.add("  <white>/role manage</white> <dark_gray>-</dark_gray> <gray>Open the dialog role manager</gray>");
        return List.of(
                new HelpPage("Player (1/2)", PLAYER_PAGE_ONE),
                new HelpPage("Player (2/2)", PLAYER_PAGE_TWO),
                new HelpPage("Admin - Players (1/2)", adminPlayersOne),
                new HelpPage("Admin - Players (2/2)", ADMIN_PLAYERS_PAGE_TWO),
                new HelpPage("Admin - Moderation", ADMIN_MODERATION_PAGE),
                new HelpPage("Admin - Tools", ADMIN_TOOLS_PAGE),
                new HelpPage("Server", SERVER_PAGE));
    }

    private static String navigation(int page, int total) {
        StringBuilder nav = new StringBuilder();
        nav.append(button(page > 1, "/c0ral help " + (page - 1), "[Prev]", "Open page " + (page - 1)));
        nav.append(" <dark_gray>|</dark_gray> <gray>Page ").append(page).append(" of ").append(total)
                .append("</gray> <dark_gray>|</dark_gray> ");
        nav.append(button(page < total, "/c0ral help " + (page + 1), "[Next]", "Open page " + (page + 1)));
        return nav.toString();
    }

    private static String button(boolean enabled, String command, String label, String hover) {
        if (!enabled) {
            return "<dark_gray>" + label + "</dark_gray>";
        }
        return "<white><underlined><click:run_command:'" + command + "'><hover:show_text:'" + hover
                + "'>" + label + "</hover></click></underlined></white>";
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

    /**
     * Returns a help page for a /help topic or command name, or null when the topic is not c0ral's.
     */
    public static Component helpForTopic(String rawTopic, boolean visitorModeEnabled) {
        if (rawTopic == null) {
            return null;
        }
        String topic = rawTopic.toLowerCase(Locale.ROOT);
        if (topic.equals("c0ral") || topic.equals("coral")) {
            return component(visitorModeEnabled);
        }
        if (topic.equals("moderation") || topic.equals("mod")) {
            return moderationComponent();
        }
        if (topic.equals("role") || topic.equals("roles")) {
            return roleComponent();
        }
        if ((topic.equals("visitor") || topic.equals("gate")) && !visitorModeEnabled) {
            return Component.text(
                    "Visitor mode is disabled. Enable it in /c0ral setup or set visitor-mode.enabled: true in config.yml.",
                    NamedTextColor.RED);
        }
        return commandComponent(topic);
    }

    public static Component commandComponent(String topic) {
        if (topic == null) {
            return null;
        }
        HelpEntry entry = COMMANDS.get(topic.toLowerCase(Locale.ROOT));
        return entry == null ? null : render(entry);
    }

    public static List<String> topicNames() {
        return COMMANDS.keySet().stream().sorted().toList();
    }

    private static Component render(HelpEntry entry) {
        Component out = Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(" /" + entry.name, NamedTextColor.WHITE));
        if (entry.aliases != null && !entry.aliases.isBlank()) {
            out = out.append(Component.text(" (" + entry.aliases + ")", NamedTextColor.GRAY));
        }
        out = out.append(Component.newline())
                .append(Component.text("----------------------------------------", NamedTextColor.DARK_GRAY))
                .append(Component.newline())
                .append(label("Permission: "))
                .append(Component.text(entry.permission, NamedTextColor.WHITE));
        for (String usageLine : entry.usage) {
            out = out.append(Component.newline())
                    .append(label("Usage: "))
                    .append(Component.text(usageLine, NamedTextColor.WHITE));
        }
        out = out.append(Component.newline())
                .append(label("Description: "))
                .append(Component.text(entry.description, NamedTextColor.WHITE));
        for (String note : entry.notes) {
            out = out.append(Component.newline())
                    .append(label("Note: "))
                    .append(Component.text(note, NamedTextColor.WHITE));
        }
        if (!entry.examples.isEmpty()) {
            out = out.append(Component.newline()).append(label("Examples:"));
            for (String example : entry.examples) {
                String command = example.startsWith("/") ? example : "/" + example;
                Component exampleComponent = Component.text("  " + command, NamedTextColor.WHITE)
                        .clickEvent(ClickEvent.suggestCommand(command))
                        .hoverEvent(HoverEvent.showText(Component.text(
                                "Click to put this command in your chat box", NamedTextColor.GRAY)));
                out = out.append(Component.newline()).append(exampleComponent);
            }
        }
        return out;
    }

    private static Component label(String text) {
        return Component.text(text, NamedTextColor.GRAY);
    }

    private static void registerCommands() {
        register(entry(
                "about", null, "everyone",
                List.of("/about"),
                "Show the c0ral version link, server uptime, plugin count, and any available update.",
                List.of("/c0ral about also opens this page."),
                "/about", "/c0ral about", "/about c0ral"));

        register(entry(
                "tps", null, "c0ral.tps",
                List.of("/tps"),
                "Show server TPS for the last 1, 5, and 15 minutes.",
                List.of(),
                "/tps"));

        register(entry(
                "afk", null, "c0ral.afk",
                List.of("/afk [reason]", "/afk auto", "/afk auto on", "/afk auto off"),
                "Toggle AFK status. AFK players cannot be damaged, and mobs cannot target, push, or cram them. Automatic AFK is on by default and marks players AFK after 5 minutes without activity; /afk auto off turns it off for you.",
                List.of("Turning AFK on manually counts down 5 seconds; moving, chatting, or running /afk again cancels the countdown.",
                        "Automatic AFK uses the same chat messages as manual /afk. Moving, chatting, or interacting shows that you are no longer AFK.",
                        "The tab list shows one gray [AFK] label, refreshed every 5 minutes. After 5 minutes it adds the elapsed time in 5 minute steps, such as [AFK 5m] or [AFK 1h].",
                        "Moving or chatting ends AFK early, and 5 minutes of inactivity marks you AFK automatically."),
                "/afk", "/afk getting food", "/afk auto off", "/afk auto on"));

        register(entry(
                "pvp", null, "everyone",
                List.of("/pvp", "/pvp on", "/pvp off"),
                "Toggle harmless PvP. Both players must have PvP on to damage each other. A PvP death respawns you instantly where you died with your inventory, armor, XP, and hunger intact, and nothing drops.",
                List.of("If an admin turns the PvP system off, normal vanilla PvP applies."),
                "/pvp", "/pvp on", "/pvp off"));

        register(entry(
                "name", "alias /nick", "c0ral.name (others need c0ral.name.admin)",
                List.of("/name set <nickname>", "/name remove", "/name set <player> <nickname>", "/name remove <player>"),
                "Set or remove your nickname. Nicknames are 1 to 16 visible letters, numbers, or underscores and replace your IGN in chat, the tab list, and your name tag. Legacy color codes like &4&l work. Admins with c0ral.name.admin can set or remove another player's nickname.",
                List.of(),
                "/name set Kevin", "/name remove", "/name set Steve Kevin", "/name remove Steve"), "nick");

        register(entry(
                "realname", null, "c0ral.realname",
                List.of("/realname <nickname>"),
                "Show the real IGN of the player using a nickname. The real name is linked to their NameMC profile.",
                List.of(),
                "/realname hi"));

        register(entry(
                "seen", null, "c0ral.seen",
                List.of("/seen <player>"),
                "Show a player's role, visitor state, nickname, join/last-seen times, and for admins their last logout location.",
                List.of("Admins with c0ral.admin.spectate see the last logout location and can click it to teleport there in admin mode."),
                "/seen Steve"));

        register(entry(
                "profile", null, "c0ral.profile",
                List.of("/profile [user]", "/profile setup", "/profile clear"),
                "View a player's profile or edit your own. /profile setup opens the profile dialog for nickname, Discord, country, bio, and pronouns. /profile clear removes your profile.",
                List.of(),
                "/profile", "/profile Steve", "/profile setup", "/profile clear"));

        register(entry(
                "msg", "aliases /tell, /whisper, /w", "c0ral.msg",
                List.of("/msg <player> <message>", "/tell <player> <message>", "/whisper <player> <message>", "/w <player> <message>"),
                "Send a private message to an online player. The message is shown as [You -> player] and [player -> You]. Legacy color codes like &4&l work.",
                List.of("Use /r <message> to reply to the last player you messaged."),
                "/msg Steve hello there", "/tell Steve hello", "/whisper Steve hello", "/w Steve hello"),
                "tell", "whisper", "w");

        register(entry(
                "r", "alias /reply", "c0ral.msg",
                List.of("/r <message>", "/reply <message>"),
                "Reply to the last player you exchanged private messages with. If they are offline, use /mail instead.",
                List.of(),
                "/r see you soon", "/reply see you soon"), "reply");

        register(entry(
                "mail", null, "c0ral.mail",
                List.of("/mail", "/mail read", "/mail clear", "/mail <player> <message>", "/mail send <player> <message>"),
                "Send mail to an online or offline player, or read your inbox. Reading mail shows the sender, time, and message, then marks it read.",
                List.of("Unread mail is shown in your private join message.",
                        "Legacy color codes like &4&l work in mail messages."),
                "/mail", "/mail read", "/mail clear", "/mail Steve hello", "/mail send Steve hello"));

        register(entry(
                "dnd", "subcommands on|off", "everyone",
                List.of("/dnd", "/dnd on", "/dnd off"),
                "Toggle do not disturb. While on, you do not receive staff system notifications such as admin alerts, chest monitor alerts, new visitor notices, or banned join attempts.",
                List.of("Your preference is saved in dnd.yml and still lets server-wide warnings through."),
                "/dnd", "/dnd on", "/dnd off"));

        register(entry(
                "locker", "alias /l", "everyone",
                List.of("/locker", "/locker allow <player>", "/locker remove <player>"),
                "Toggle locker mode. While on, right-click your own containers to lock or unlock them. Locked containers cannot be opened by other players, but you, trusted players, and staff with c0ral.locker.admin can open them.",
                List.of("Right-clicking a container in locker mode toggles the lock without opening it."),
                "/locker", "/locker allow Steve", "/locker remove Steve", "/l"), "l");

        register(entry(
                "discord", "subcommand aliases: hide/off, show/on, setup/config", "everyone (/discord configure and /discord silence need c0ral.discord.admin)",
                List.of("/discord", "/discord status", "/discord disable", "/discord enable", "/discord configure", "/discord silence"),
                "Hide your chat messages from Discord mirroring or show them again. Anyone can use disable and enable, including visitors. /discord status shows the current setting with a clickable toggle button. /discord configure opens the admin setup dialog for bot or webhook mode. /discord silence disconnects the bot temporarily and posts a notice in Discord; running it again reconnects it.",
                List.of("Hidden messages still appear in Discord with their contents replaced by 'Message contents hidden.'"),
                "/discord disable", "/discord enable", "/discord status", "/discord configure", "/discord silence"));

        register(entry(
                "visitor", null, "c0ral.visitor",
                List.of("/visitor <player> <on|off>", "/visitor <player>", "/visitor list"),
                "Toggle visitor mode for a player or list all current visitors. Running /visitor <player> off whitelists them and restores their previous gamemode; on puts them back into visitor mode without touching their inventory.",
                List.of("Visitors are automatically added to the whitelist file."),
                "/visitor Steve off", "/visitor Steve on", "/visitor Steve", "/visitor list"));

        register(entry(
                "gate", null, "c0ral.visitor",
                List.of("/gate open", "/gate close"),
                "Turn the server whitelist off with /gate open so new players can join as visitors, or turn it on with /gate close while keeping existing visitors whitelisted.",
                List.of(),
                "/gate open", "/gate close"));

        register(entry(
                "ban", null, "c0ral.moderation.ban",
                List.of("/ban <player> [duration|permanent] [reason]"),
                "Ban a player permanently or for a duration. Durations combine units such as 1d1hr2m, 300d, or 5yr. Leaving out a duration makes the ban permanent.",
                List.of("Use /unban to lift a ban. Use /ipban to also ban known IP addresses."),
                "/ban Steve", "/ban Steve 1d1hr2m Griefing", "/ban Steve 5yr Severe grief", "/ban Steve permanent Ban evasion"));

        register(entry(
                "ipban", null, "c0ral.moderation.ban",
                List.of("/ipban <player> [duration|permanent] [reason]"),
                "Ban a player permanently or for a duration and also ban every IP address they have connected from. New accounts from those IPs are blocked on join.",
                List.of(),
                "/ipban Steve", "/ipban Steve 30d Ban evasion", "/ipban Steve 1d1hr2m Alt abuse"));

        register(entry(
                "unban", "alias /pardon", "c0ral.moderation.ban",
                List.of("/unban <player>", "/pardon <player>"),
                "Unban a player and lift any IP bans tied to their account.",
                List.of(),
                "/unban Steve", "/pardon Steve"), "pardon");

        register(entry(
                "kick", null, "c0ral.moderation.kick",
                List.of("/kick <player> [reason]"),
                "Kick an online player and record the kick in their moderation history.",
                List.of(),
                "/kick Steve", "/kick Steve Spamming"));

        register(entry(
                "mute", null, "c0ral.moderation.mute",
                List.of("/mute <player> [duration|permanent] [reason]"),
                "Mute a player so they cannot chat. No duration means permanent.",
                List.of("Durations combine units such as 2hr, 1d, or 7d. Use /unmute to lift a mute."),
                "/mute Steve", "/mute Steve 2hr Spamming", "/mute Steve 7d Repeated spam"));

        register(entry(
                "unmute", null, "c0ral.moderation.mute",
                List.of("/unmute <player>"),
                "Unmute a muted player.",
                List.of(),
                "/unmute Steve"));

        register(entry(
                "warn", null, "c0ral.moderation.warn",
                List.of("/warn <player> [duration|permanent] [reason]"),
                "Warn a player. Warnings expire after 30 days by default unless a duration or permanent is given.",
                List.of("Durations combine units such as 7d, 30d, or 1d1hr2m."),
                "/warn Steve", "/warn Steve Griefing at spawn", "/warn Steve 7d Spamming", "/warn Steve permanent Repeat offence"));

        register(entry(
                "history", null, "c0ral.moderation.history",
                List.of("/history <player>"),
                "Show a player's profile, moderation history (bans, IP bans, kicks, mutes, warnings), last IP, last seen time, aliases, and other accounts that connected from the same IP.",
                List.of(),
                "/history Steve"));

        register(entry(
                "stop", null, "c0ral.admin.stop",
                List.of("/stop", "/stop warn <duration>", "/stop cancel"),
                "Stop the server immediately, or warn players and schedule a shutdown with /stop warn. /stop cancel cancels a scheduled warned shutdown.",
                List.of("Durations use units such as 30s, 5m, 1hr, or 1d1hr2m."),
                "/stop", "/stop warn 5m", "/stop warn 1hr", "/stop cancel"));

        register(entry(
                "amnesia", "aliases /clearchat, /chat clear", "c0ral.amnesia",
                List.of("/amnesia", "/clearchat", "/chat clear"),
                "Flood chat with 60 blank lines and clear it for every online player.",
                List.of(),
                "/amnesia", "/clearchat", "/chat clear"), "clearchat");

        register(entry(
                "chat", "subcommand /chat clear", "c0ral.amnesia",
                List.of("/chat clear"),
                "Clear the chat for every online player. Same as /amnesia.",
                List.of(),
                "/chat clear"));

        register(entry(
                "admin", "alias /spectate", "c0ral.admin.spectate",
                List.of("/admin", "/spectate"),
                "Enter or leave admin mode. Admin mode gives you a temporary inventory and spectator mode; leaving restores your location, gamemode, inventory, flight, and night vision.",
                List.of(),
                "/admin", "/spectate"), "spectate");

        register(entry(
                "target", null, "c0ral.admin.spectate",
                List.of("/target", "/target <player>", "/target <x> <z>", "/target <x> <y> <z>", "/target <x> <z> <world>", "/target <x> <y> <z> <world>"),
                "Teleport in admin mode to yourself, a player, or coordinates. Two numbers mean X Z at the highest block. Three numbers are X Y Z. Add a world name to target another world.",
                List.of(),
                "/target Steve", "/target 100 64 -200", "/target 100 64 -200 world_nether", "/target 100 -200 world"));

        register(entry(
                "spawn", "alias /targetspawn", "c0ral.admin.spectate",
                List.of("/spawn [world]"),
                "Enter admin mode at the spawn of your current world, or at the spawn of a named world.",
                List.of(),
                "/spawn", "/spawn world", "/spawn world_the_end"), "targetspawn");

        register(entry(
                "back", null, "c0ral.admin.spectate",
                List.of("/back"),
                "Move back in your admin teleport history.",
                List.of(),
                "/back"));

        register(entry(
                "forward", null, "c0ral.admin.spectate",
                List.of("/forward"),
                "Move forward in your admin teleport history.",
                List.of(),
                "/forward"));

        register(entry(
                "reveal", "alias /show", "c0ral.admin.spectate",
                List.of("/reveal", "/show"),
                "Reveal yourself while in admin mode by switching to survival at your current location while keeping the temporary inventory and damage immunity.",
                List.of(),
                "/reveal", "/show"), "show");

        register(entry(
                "fullbright", "alias /nightvision", "c0ral.admin.spectate",
                List.of("/fullbright", "/nightvision"),
                "Toggle night vision while in admin mode.",
                List.of(),
                "/fullbright", "/nightvision"), "nightvision");

        register(entry(
                "yell", null, "c0ral.admin.yell",
                List.of("/yell <player> <message>"),
                "Show a large title message to a player.",
                List.of(),
                "/yell Steve Event starting soon", "/yell Steve Please return to spawn"));

        register(entry(
                "freeze", null, "c0ral.admin.freeze",
                List.of("/freeze <player>"),
                "Freeze a player so they cannot move.",
                List.of("Use /unfreeze to release them."),
                "/freeze Steve"));

        register(entry(
                "unfreeze", null, "c0ral.admin.freeze",
                List.of("/unfreeze <player>"),
                "Unfreeze a frozen player.",
                List.of(),
                "/unfreeze Steve"));

        register(entry(
                "monitor", null, "c0ral.admin.monitor",
                List.of("/monitor"),
                "Toggle chest monitoring alerts. While on, staff with c0ral.admin.alerts get a chat alert and ping when a player takes items from a container they do not own.",
                List.of(),
                "/monitor"));

        register(entry(
                "backup", null, "c0ral.backup",
                List.of("/backup", "/backup create", "/backup list", "/backup setup"),
                "Create a manual backup, list existing backups, or open the backup setup dialog for automatic backups, retention, warnings, restart behavior, storage, and cloud uploads.",
                List.of("Manual backups also run with /backup now and /backup run."),
                "/backup", "/backup create", "/backup list", "/backup setup"));
    }

    private static HelpEntry entry(String name, String aliases, String permission,
                                   List<String> usage, String description, List<String> notes,
                                   String... examples) {
        return new HelpEntry(name, aliases, permission, usage, description, notes, List.of(examples));
    }

    private static void register(HelpEntry entry, String... extraKeys) {
        COMMANDS.put(entry.name.toLowerCase(Locale.ROOT), entry);
        for (String key : extraKeys) {
            COMMANDS.put(key.toLowerCase(Locale.ROOT), entry);
        }
    }

    private record HelpEntry(String name, String aliases, String permission, List<String> usage,
                             String description, List<String> notes, List<String> examples) {
    }
}

package postworlddiary.c0ral;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import postworlddiary.c0ral.admin.AdminActionCommand;
import postworlddiary.c0ral.admin.AdminActionCommand.Action;
import postworlddiary.c0ral.admin.AdminManager;
import postworlddiary.c0ral.afk.AfkCommand;
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.backup.BackupManager;
import postworlddiary.c0ral.chat.ChatListener;
import postworlddiary.c0ral.chat.PlayerHeadRenderer;
import postworlddiary.c0ral.discord.DiscordCommand;
import postworlddiary.c0ral.discord.DiscordManager;
import postworlddiary.c0ral.discord.DiscordSetupDialog;
import postworlddiary.c0ral.command.AboutCommand;
import postworlddiary.c0ral.command.AmnesiaCommand;
import postworlddiary.c0ral.command.BackupCommand;
import postworlddiary.c0ral.command.BackupSetupDialog;
import postworlddiary.c0ral.command.BanCommand;
import postworlddiary.c0ral.command.C0ralHelpCommand;
import postworlddiary.c0ral.command.C0ralSetupDialog;
import postworlddiary.c0ral.command.ChatCommand;
import postworlddiary.c0ral.command.DndCommand;
import postworlddiary.c0ral.command.GateCommand;
import postworlddiary.c0ral.command.HelpCommand;
import postworlddiary.c0ral.command.HistoryCommand;
import postworlddiary.c0ral.command.KickCommand;
import postworlddiary.c0ral.command.LockerCommand;
import postworlddiary.c0ral.command.MuteCommand;
import postworlddiary.c0ral.command.NameCommand;
import postworlddiary.c0ral.command.MailCommand;
import postworlddiary.c0ral.command.MonitorCommand;
import postworlddiary.c0ral.command.MsgCommand;
import postworlddiary.c0ral.command.ProfileCommand;
import postworlddiary.c0ral.command.PvpCommand;
import postworlddiary.c0ral.command.RealNameCommand;
import postworlddiary.c0ral.command.ReplyCommand;
import postworlddiary.c0ral.command.RoleCommand;
import postworlddiary.c0ral.command.RoleManagerDialog;
import postworlddiary.c0ral.command.SeenCommand;
import postworlddiary.c0ral.command.StopCommand;
import postworlddiary.c0ral.command.TpsCommand;
import postworlddiary.c0ral.command.VisitorCommand;
import postworlddiary.c0ral.command.WarnCommand;
import postworlddiary.c0ral.listener.PlayerConnectionListener;
import postworlddiary.c0ral.locker.LockerManager;
import postworlddiary.c0ral.message.MailManager;
import postworlddiary.c0ral.message.MessageManager;
import postworlddiary.c0ral.moderation.ModerationManager;
import postworlddiary.c0ral.monitor.MonitorManager;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.notify.NotificationManager;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.profile.ProfileSetupDialog;
import postworlddiary.c0ral.pvp.PvpManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.roles.VisitorListener;
import postworlddiary.c0ral.skin.SkinManager;
import postworlddiary.c0ral.tablist.TablistManager;
import postworlddiary.c0ral.update.UpdateChecker;
import postworlddiary.c0ral.veinminer.VeinminerManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;

public final class C0ralPlugin extends JavaPlugin {

    private RoleManager roleManager;
    private NicknameManager nicknameManager;
    private TablistManager tablistManager;
    private ProfileManager profileManager;
    private ProfileSetupDialog profileSetupDialog;
    private C0ralSetupDialog setupDialog;
    private AfkManager afkManager;
    private AdminManager adminManager;
    private PvpManager pvpManager;
    private BackupManager backupManager;
    private MonitorManager monitorManager;
    private LockerManager lockerManager;
    private ModerationManager moderationManager;
    private UpdateChecker updateChecker;
    private DiscordManager discordManager;
    private MailManager mailManager;
    private MessageManager messageManager;
    private NotificationManager notificationManager;

    public File getJarFile() {
        return getFile();
    }

    @Override
    public void onEnable() {
        getComponentLogger().info(C0ralBanner.component(getPluginMeta().getVersion()));
        saveDefaultConfig();

        updateChecker = new UpdateChecker(this);
        updateChecker.setUpdateListener(info ->
                getComponentLogger().info(C0ralBanner.updateComponent(info)));
        updateChecker.start();

        roleManager = new RoleManager(this);
        roleManager.load();
        if (!getConfig().contains("messages.max-length", true)) {
            getConfig().set("messages.max-length", 256);
            roleManager.grantDefaultPermissions(List.of("c0ral.msg", "c0ral.mail"));
            saveConfig();
        }

        notificationManager = new NotificationManager(this, roleManager);
        notificationManager.load();

        PlayerHeadRenderer headRenderer = new PlayerHeadRenderer();
        nicknameManager = new NicknameManager(this, roleManager, headRenderer);
        nicknameManager.load();

        profileManager = new ProfileManager(this);
        profileManager.load();

        mailManager = new MailManager(this);
        mailManager.load();
        messageManager = new MessageManager();

        moderationManager = new ModerationManager(this);
        moderationManager.load();

        afkManager = new AfkManager(this, nicknameManager, roleManager);
        afkManager.start();
        adminManager = new AdminManager(notificationManager);
        pvpManager = new PvpManager(this, roleManager);

        backupManager = new BackupManager(this);
        backupManager.start();
        BackupSetupDialog backupSetupDialog = new BackupSetupDialog(this, backupManager);

        monitorManager = new MonitorManager(this, notificationManager);
        monitorManager.load();

        lockerManager = new LockerManager(this, roleManager, monitorManager);
        lockerManager.load();

        tablistManager = new TablistManager(this);
        tablistManager.start();

        RoleManagerDialog roleManagerDialog = new RoleManagerDialog(
                roleManager, nicknameManager, afkManager, tablistManager);
        profileSetupDialog = new ProfileSetupDialog(this, profileManager, nicknameManager, afkManager);
        setupDialog = new C0ralSetupDialog(this, tablistManager, roleManager,
                nicknameManager, afkManager);
        discordManager = new DiscordManager(this, nicknameManager);
        discordManager.start();
        DiscordSetupDialog discordSetupDialog = new DiscordSetupDialog(this, discordManager);
        ChatListener chatListener = new ChatListener(
                this, nicknameManager, afkManager, headRenderer, moderationManager, discordManager);
        SkinManager skinManager = new SkinManager(this, nicknameManager, tablistManager, chatListener);

        // Register through Paper's Brigadier lifecycle so our /tps replaces Bukkit's built-in /tps
        // instead of being hidden behind the namespaced command.
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            AboutCommand aboutCommand = new AboutCommand(this, updateChecker);
            event.registrar().register(
                    "about",
                    "Show information about c0ral and the server.",
                    aboutCommand);
            event.registrar().register(
                    "help",
                    "Show c0ral help pages or vanilla command help.",
                    new HelpCommand(roleManager));
            event.registrar().register(
                    "c0ral",
                    "Show the c0ral help page.",
                    List.of("coral"),
                    new C0ralHelpCommand(this, roleManager, updateChecker, setupDialog, aboutCommand));
            event.registrar().register(
                    "tps",
                    "Show the server TPS for the last 1, 5, and 15 minutes.",
                    new TpsCommand(roleManager));
            event.registrar().register(
                    "name",
                    "Set or remove your nickname.",
                    List.of("nick"),
                    new NameCommand(nicknameManager, tablistManager, afkManager, roleManager,
                            profileManager));
            event.registrar().register(
                    "realname",
                    "Show the real IGN of a player with a nickname.",
                    new RealNameCommand(nicknameManager, roleManager));
            event.registrar().register(
                    "seen",
                    "Show a player's role, visitor status, and last seen time.",
                    new SeenCommand(profileManager, roleManager, nicknameManager));
            event.registrar().register(
                    "profile",
                    "View a player's profile, or edit or clear your own.",
                    new ProfileCommand(profileManager, nicknameManager, profileSetupDialog, roleManager));
            event.registrar().register(
                    "msg",
                    "Send a private message to an online player.",
                    List.of("tell", "whisper", "w"),
                    new MsgCommand(this, messageManager, roleManager));
            event.registrar().register(
                    "r",
                    "Reply to the last player who messaged you.",
                    List.of("reply"),
                    new ReplyCommand(this, messageManager, roleManager));
            event.registrar().register(
                    "mail",
                    "Send mail to a player or read your inbox.",
                    new MailCommand(this, mailManager, profileManager, roleManager));
            event.registrar().register(
                    "afk",
                    "Toggle your AFK status.",
                    new AfkCommand(afkManager, roleManager));
            event.registrar().register(
                    "dnd",
                    "Toggle do not disturb for staff system notifications.",
                    new DndCommand(notificationManager));
            event.registrar().register(
                    "visitor",
                    "Put a player into or out of visitor mode, or list visitors.",
                    new VisitorCommand(roleManager, nicknameManager, afkManager, tablistManager));
            event.registrar().register(
                    "gate",
                    "Open or close the server whitelist gate for visitors.",
                    new GateCommand(roleManager));
            event.registrar().register(
                    "pvp",
                    "Toggle whether other players can damage you.",
                    new PvpCommand(this, roleManager));
            event.registrar().register(
                    "role",
                    "Show, list, or set player roles.",
                    new RoleCommand(roleManager, nicknameManager, afkManager, tablistManager,
                            roleManagerDialog));
            event.registrar().register(
                    "backup",
                    "Create or list server backups, or configure backup warnings.",
                    new BackupCommand(backupManager, roleManager, backupSetupDialog));
            event.registrar().register(
                    "monitor",
                    "Toggle chest monitoring alerts for staff.",
                    new MonitorCommand(monitorManager, roleManager));
            event.registrar().register(
                    "locker",
                    "Toggle container locker mode or manage trusted players.",
                    List.of("l"),
                    new LockerCommand(lockerManager, profileManager));
            event.registrar().register(
                    "discord",
                    "Configure Discord integration or hide your messages from Discord.",
                    new DiscordCommand(this, discordManager, roleManager, discordSetupDialog));
            event.registrar().register(
                    "ban",
                    "Ban a player permanently or for a duration.",
                    new BanCommand(moderationManager, profileManager, roleManager, BanCommand.Kind.BAN));
            event.registrar().register(
                    "unban",
                    "Unban a player and lift their IP bans.",
                    List.of("pardon"),
                    new BanCommand(moderationManager, profileManager, roleManager, BanCommand.Kind.UNBAN));
            event.registrar().register(
                    "ipban",
                    "Ban a player and every IP address they have used.",
                    new BanCommand(moderationManager, profileManager, roleManager, BanCommand.Kind.IPBAN));
            event.registrar().register(
                    "kick",
                    "Kick a player.",
                    new KickCommand(moderationManager, profileManager, roleManager));
            event.registrar().register(
                    "mute",
                    "Mute a player.",
                    new MuteCommand(moderationManager, profileManager, roleManager, MuteCommand.Kind.MUTE));
            event.registrar().register(
                    "unmute",
                    "Unmute a player.",
                    new MuteCommand(moderationManager, profileManager, roleManager, MuteCommand.Kind.UNMUTE));
            event.registrar().register(
                    "warn",
                    "Warn a player. Warnings expire after 30 days unless permanent.",
                    new WarnCommand(moderationManager, profileManager, roleManager));
            event.registrar().register(
                    "history",
                    "Show a player's profile, moderation history, IPs, and alts.",
                    new HistoryCommand(moderationManager, profileManager, nicknameManager, roleManager));
            event.registrar().register(
                    "stop",
                    "Stop the server immediately or schedule a warned shutdown.",
                    new StopCommand(this, roleManager));

            AmnesiaCommand amnesia = new AmnesiaCommand(roleManager);
            event.registrar().register(
                    "amnesia",
                    "Clear the chat for every online player.",
                    List.of("clearchat"),
                    amnesia);
            event.registrar().register(
                    "chat",
                    "Chat commands, including /chat clear.",
                    new ChatCommand(amnesia));
            event.registrar().register(
                    "admin",
                    "Enter or leave admin mode.",
                    List.of("spectate"),
                    new AdminActionCommand(adminManager, roleManager, Action.ADMIN));
            event.registrar().register(
                    "target",
                    "Teleport in admin mode to a player or location.",
                    new AdminActionCommand(adminManager, roleManager, Action.TARGET));
            event.registrar().register(
                    "spawn",
                    "Enter admin mode at a world spawn.",
                    List.of("targetspawn"),
                    new AdminActionCommand(adminManager, roleManager, Action.SPAWN));
            event.registrar().register(
                    "back",
                    "Move back in admin teleport history.",
                    new AdminActionCommand(adminManager, roleManager, Action.BACK));
            event.registrar().register(
                    "forward",
                    "Move forward in admin teleport history.",
                    new AdminActionCommand(adminManager, roleManager, Action.FORWARD));
            event.registrar().register(
                    "reveal",
                    "Reveal yourself while in admin mode.",
                    List.of("show"),
                    new AdminActionCommand(adminManager, roleManager, Action.REVEAL));
            event.registrar().register(
                    "fullbright",
                    "Toggle fullbright in admin mode.",
                    List.of("nightvision"),
                    new AdminActionCommand(adminManager, roleManager, Action.FULLBRIGHT));
            event.registrar().register(
                    "yell",
                    "Show a large title to a player.",
                    new AdminActionCommand(adminManager, roleManager, Action.YELL));
            event.registrar().register(
                    "freeze",
                    "Freeze a player.",
                    new AdminActionCommand(adminManager, roleManager, Action.FREEZE));
            event.registrar().register(
                    "unfreeze",
                    "Unfreeze a player.",
                    new AdminActionCommand(adminManager, roleManager, Action.UNFREEZE));
        });

        getServer().getPluginManager().registerEvents(chatListener, this);
        getServer().getPluginManager().registerEvents(tablistManager, this);
        getServer().getPluginManager().registerEvents(profileSetupDialog, this);
        getServer().getPluginManager().registerEvents(setupDialog, this);
        getServer().getPluginManager().registerEvents(discordSetupDialog, this);
        getServer().getPluginManager().registerEvents(discordManager, this);
        getServer().getPluginManager().registerEvents(afkManager, this);
        getServer().getPluginManager().registerEvents(adminManager, this);
        getServer().getPluginManager().registerEvents(pvpManager, this);
        getServer().getPluginManager().registerEvents(monitorManager, this);
        getServer().getPluginManager().registerEvents(new VisitorListener(roleManager), this);
        getServer().getPluginManager().registerEvents(new VeinminerManager(this), this);
        getServer().getPluginManager().registerEvents(lockerManager, this);
        getServer().getPluginManager().registerEvents(
                new PlayerConnectionListener(
                        this, roleManager, nicknameManager, tablistManager, profileManager, skinManager,
                        moderationManager, backupManager, mailManager, notificationManager),
                this);

        getLogger().info("c0ral enabled.");
    }

    @Override
    public void onDisable() {
        if (tablistManager != null) {
            tablistManager.stop();
        }
        if (afkManager != null) {
            afkManager.stop();
        }
        if (discordManager != null) {
            discordManager.shutdown();
        }
        if (profileSetupDialog != null) {
            profileSetupDialog.restoreAll();
        }
        if (adminManager != null) {
            adminManager.shutdown();
        }
        if (backupManager != null) {
            backupManager.stop();
        }
        if (monitorManager != null) {
            monitorManager.shutdown();
        }
        if (lockerManager != null) {
            lockerManager.shutdown();
        }
        if (moderationManager != null) {
            moderationManager.save();
        }
        if (mailManager != null) {
            mailManager.save();
        }
        if (notificationManager != null) {
            notificationManager.save();
        }
        if (updateChecker != null) {
            updateChecker.stop();
        }
        if (nicknameManager != null) {
            nicknameManager.save();
        }
        if (profileManager != null) {
            profileManager.save();
        }
        if (roleManager != null) {
            roleManager.save();
        }
        getLogger().info("c0ral disabled.");
    }
}

package postworlddiary.c0ral;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import postworlddiary.c0ral.admin.AdminActionCommand;
import postworlddiary.c0ral.admin.AdminActionCommand.Action;
import postworlddiary.c0ral.admin.AdminManager;
import postworlddiary.c0ral.afk.AfkCommand;
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.backup.BackupManager;
import postworlddiary.c0ral.chat.ChatListener;
import postworlddiary.c0ral.command.AboutCommand;
import postworlddiary.c0ral.command.AmnesiaCommand;
import postworlddiary.c0ral.command.BackupCommand;
import postworlddiary.c0ral.command.C0ralHelpCommand;
import postworlddiary.c0ral.command.ChatCommand;
import postworlddiary.c0ral.command.HelpListener;
import postworlddiary.c0ral.command.NameCommand;
import postworlddiary.c0ral.command.MonitorCommand;
import postworlddiary.c0ral.command.ProfileCommand;
import postworlddiary.c0ral.command.RealNameCommand;
import postworlddiary.c0ral.command.RoleCommand;
import postworlddiary.c0ral.command.SeenCommand;
import postworlddiary.c0ral.command.TpsCommand;
import postworlddiary.c0ral.command.VisitorCommand;
import postworlddiary.c0ral.listener.PlayerConnectionListener;
import postworlddiary.c0ral.monitor.MonitorManager;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.profile.ProfileSetupDialog;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.roles.VisitorListener;
import postworlddiary.c0ral.skin.SkinManager;
import postworlddiary.c0ral.tablist.TablistManager;
import postworlddiary.c0ral.update.UpdateChecker;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;

public final class C0ralPlugin extends JavaPlugin {

    private RoleManager roleManager;
    private NicknameManager nicknameManager;
    private TablistManager tablistManager;
    private ProfileManager profileManager;
    private ProfileSetupDialog profileSetupDialog;
    private AfkManager afkManager;
    private AdminManager adminManager;
    private BackupManager backupManager;
    private MonitorManager monitorManager;
    private UpdateChecker updateChecker;

    public File getJarFile() {
        return getFile();
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();

        updateChecker = new UpdateChecker(this);
        updateChecker.start();

        roleManager = new RoleManager(this);
        roleManager.load();

        nicknameManager = new NicknameManager(this, roleManager);
        nicknameManager.load();

        profileManager = new ProfileManager(this);
        profileManager.load();

        afkManager = new AfkManager(this, nicknameManager);
        adminManager = new AdminManager(roleManager);

        backupManager = new BackupManager(this);
        backupManager.start();

        monitorManager = new MonitorManager(this, roleManager);
        monitorManager.load();

        tablistManager = new TablistManager(this);
        tablistManager.start();

        profileSetupDialog = new ProfileSetupDialog(this, profileManager, nicknameManager, afkManager);
        SkinManager skinManager = new SkinManager(this, nicknameManager, tablistManager);

        // Register through Paper's Brigadier lifecycle so our /tps replaces Bukkit's built-in /tps
        // instead of being hidden behind the namespaced command.
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            event.registrar().register(
                    "about",
                    "Show information about c0ral and the server.",
                    new AboutCommand(this, updateChecker));
            event.registrar().register(
                    "c0ral",
                    "Show the c0ral help page.",
                    List.of("coral"),
                    new C0ralHelpCommand(this, roleManager, updateChecker));
            event.registrar().register(
                    "tps",
                    "Shows the server TPS for the last 1, 5, and 15 minutes.",
                    new TpsCommand(roleManager));
            event.registrar().register(
                    "name",
                    "Set or remove your nickname.",
                    List.of("nick"),
                    new NameCommand(nicknameManager, tablistManager, afkManager, roleManager));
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
                    "View a player's profile, or set up/clear your own profile.",
                    new ProfileCommand(profileManager, nicknameManager, profileSetupDialog, roleManager));
            event.registrar().register(
                    "afk",
                    "Toggle your AFK status.",
                    new AfkCommand(afkManager, roleManager));
            event.registrar().register(
                    "visitor",
                    "Put a player into or out of visitor mode, or list visitors.",
                    new VisitorCommand(roleManager, nicknameManager, afkManager, tablistManager));
            event.registrar().register(
                    "role",
                    "Show, list, or set player roles.",
                    new RoleCommand(roleManager, nicknameManager, afkManager, tablistManager));
            event.registrar().register(
                    "backup",
                    "Create or list server backups.",
                    new BackupCommand(backupManager, roleManager));
            event.registrar().register(
                    "monitor",
                    "Toggle chest monitoring alerts for staff.",
                    new MonitorCommand(monitorManager, roleManager));

            AmnesiaCommand amnesia = new AmnesiaCommand(roleManager);
            event.registrar().register(
                    "amnesia",
                    "Clears the chat for every online player.",
                    List.of("clearchat"),
                    amnesia);
            event.registrar().register(
                    "chat",
                    "Chat utilities.",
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

        getServer().getPluginManager().registerEvents(
                new ChatListener(this, nicknameManager, afkManager), this);
        getServer().getPluginManager().registerEvents(new HelpListener(), this);
        getServer().getPluginManager().registerEvents(profileSetupDialog, this);
        getServer().getPluginManager().registerEvents(afkManager, this);
        getServer().getPluginManager().registerEvents(adminManager, this);
        getServer().getPluginManager().registerEvents(monitorManager, this);
        getServer().getPluginManager().registerEvents(new VisitorListener(roleManager), this);
        getServer().getPluginManager().registerEvents(
                new PlayerConnectionListener(
                        this, roleManager, nicknameManager, tablistManager, profileManager, skinManager),
                this);

        getLogger().info("c0ral enabled: TPS, tab list, nicknames, profiles, roles, visitors, skins, AFK, chat heads, and admin tools are ready.");
    }

    @Override
    public void onDisable() {
        if (tablistManager != null) {
            tablistManager.stop();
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

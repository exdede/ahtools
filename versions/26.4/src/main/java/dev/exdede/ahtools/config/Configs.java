package dev.exdede.ahtools.config;

import dev.exdede.ahtools.AhToolsMod;
import dev.exdede.ahtools.core.DelayRule;
import dev.exdede.ahtools.gui.Theme;
import dev.exdede.ahtools.seller.ServerProfile;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Global settings. Seller pricing and delays live in presets rather than here,
 * so this file only holds what is global: the spammer's own list and delay,
 * the look of the screen, and debug logging.
 *
 * The section name and every key match what pre-1.0 builds wrote, so an
 * ahtools.json from an older build loads as is.
 *
 * Every delay here still passes through DelayRule, which clamps the floor. The
 * GUI's own minimum is a convenience, not the enforcement point.
 */
public final class Configs {
    private static final String CONFIG_FILE_NAME = AhToolsMod.MOD_ID + ".json";

    public static class General {
        public static final BoolSetting DEBUG_LOGGING = new BoolSetting(
            "debugLogging", false, "Verbose logging of every automated action and matched chat line");
        public static final StringListSetting SPAM_COMMANDS = new StringListSetting(
            "spamCommands", List.of(), "Commands the spammer sends in order");
        public static final BoolSetting SPAMMER_RANDOM_DELAY = new BoolSetting(
            "spammerRandomDelay", false, "Roll a fresh delay for every spammer message instead of using one fixed value");
        public static final IntSetting SPAMMER_DELAY_TICKS = new IntSetting(
            "spammerDelayTicks", 25, DelayRule.MIN_DELAY_TICKS, 1200,
            "Fixed delay between spammer messages, in ticks. 20 ticks is one second and is the hard minimum");
        public static final IntSetting SPAMMER_MIN_DELAY_TICKS = new IntSetting(
            "spammerMinDelayTicks", 25, DelayRule.MIN_DELAY_TICKS, 1200,
            "Shortest random delay between spammer messages, in ticks");
        public static final IntSetting SPAMMER_MAX_DELAY_TICKS = new IntSetting(
            "spammerMaxDelayTicks", 40, DelayRule.MIN_DELAY_TICKS, 1200,
            "Longest random delay between spammer messages, in ticks");

        public static final EnumSetting<Theme.Accent> GUI_ACCENT = new EnumSetting<>(
            "guiAccent", Theme.Accent.PINK, "Accent color of the AHTools screen and HUD");
        public static final IntSetting GUI_X = new IntSetting(
            "guiX", 40, 0, 4000, "Left edge of the AHTools panel, in pixels");
        public static final IntSetting GUI_Y = new IntSetting(
            "guiY", 40, 0, 4000, "Top edge of the AHTools panel, in pixels");

        public static final BoolSetting HUD_ENABLED = new BoolSetting(
            "hudEnabled", true, "Show session profit at the top of the screen");
        public static final BoolSetting HUD_SHOW_RATE = new BoolSetting(
            "hudShowRate", true, "Include profit per hour on the HUD");
        public static final BoolSetting HUD_SHOW_SALES = new BoolSetting(
            "hudShowSales", true, "Include the session sale count on the HUD");
        public static final IntSetting HUD_X = new IntSetting(
            "hudX", 500, 0, 1000, "Horizontal HUD position, in per mille of screen width");
        public static final IntSetting HUD_Y = new IntSetting(
            "hudY", 20, 0, 1000, "Vertical HUD position, in per mille of screen height");

        public static final EnumSetting<ServerProfile.Choice> SERVER_PROFILE = new EnumSetting<>(
            "serverProfile", ServerProfile.Choice.STANDARD,
            "Which server's sell command and chat lines the mod uses: STANDARD, DONUTSMP or CUSTOM (config/ahtools/profile.json)");

        public static final BoolSetting RESTOCK = new BoolSetting(
            "restock", false, "Move the next matching stack from the main inventory into the hotbar when the seller runs out. Off by default");
        public static final BoolSetting RESTOCK_ONE_PER_SLOT = new BoolSetting(
            "restockOnePerSlot", true, "Restock opens the inventory and puts one item in each empty hotbar slot, instead of moving a whole stack into one");
        public static final BoolSetting RESTOCK_WARNING_ACCEPTED = new BoolSetting(
            "restockWarningAccepted", false, "Set once the player accepted the restock warning");

        public static final IntSetting RISK_ACCEPTED_VERSION = new IntSetting(
            "riskAcceptedVersion", 0, 0, 1000,
            "Which version of the start notice the player accepted. 0 means never");

        public static final List<Setting<?>> ALL = List.of(
            DEBUG_LOGGING, SPAM_COMMANDS, SPAMMER_RANDOM_DELAY,
            SPAMMER_DELAY_TICKS, SPAMMER_MIN_DELAY_TICKS, SPAMMER_MAX_DELAY_TICKS,
            GUI_ACCENT, GUI_X, GUI_Y,
            HUD_ENABLED, HUD_SHOW_RATE, HUD_SHOW_SALES, HUD_X, HUD_Y,
            SERVER_PROFILE, RESTOCK, RESTOCK_ONE_PER_SLOT, RESTOCK_WARNING_ACCEPTED, RISK_ACCEPTED_VERSION);
    }

    private Configs() {}

    public static DelayRule spammerDelayRule() {
        return General.SPAMMER_RANDOM_DELAY.get()
            ? DelayRule.random(General.SPAMMER_MIN_DELAY_TICKS.get(), General.SPAMMER_MAX_DELAY_TICKS.get())
            : DelayRule.fixed(General.SPAMMER_DELAY_TICKS.get());
    }

    /**
     * Loads the settings and settles which server profile is active. A file
     * from before profiles existed has no choice in it and keeps the preset
     * that matches what the mod did then (see ServerProfile.migrate). The
     * result is saved at once, so the choice is on disk before any data
     * folder exists to make a later launch look like an old install.
     */
    public static void loadFromFile() {
        Path file = configFile();
        boolean existingData = Files.isRegularFile(file)
            || Files.isDirectory(file.resolveSibling(AhToolsMod.MOD_ID));
        SettingsFile.load(file, sections());
        boolean choiceSaved = SettingsFile.hasKey(file, "General", General.SERVER_PROFILE.name());
        General.SERVER_PROFILE.set(ServerProfile.migrate(existingData, choiceSaved, General.SERVER_PROFILE.get()));
        appliedProfile = null;
        applyProfile();
        SettingsFile.save(file, sections());
    }

    /** Every settings change in the GUI ends here, which is also where a changed profile choice takes effect. */
    public static void saveToFile() {
        applyProfile();
        SettingsFile.save(configFile(), sections());
    }

    private static ServerProfile.Choice appliedProfile;

    private static void applyProfile() {
        ServerProfile.Choice choice = General.SERVER_PROFILE.get();
        if (choice == appliedProfile) return;
        appliedProfile = choice;
        ServerProfile custom = choice == ServerProfile.Choice.CUSTOM
            ? ServerProfile.loadCustom(configFile().resolveSibling(AhToolsMod.MOD_ID).resolve("profile.json"),
                message -> AhToolsMod.LOGGER.warn("server profile: {}", message))
            : null;
        ServerProfile.activate(ServerProfile.resolve(choice, custom));
    }

    private static Path configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE_NAME);
    }

    private static Map<String, List<Setting<?>>> sections() {
        Map<String, List<Setting<?>>> sections = new LinkedHashMap<>();
        sections.put("General", General.ALL);
        return sections;
    }
}

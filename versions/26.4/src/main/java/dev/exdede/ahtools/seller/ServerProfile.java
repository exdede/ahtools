package dev.exdede.ahtools.seller;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.exdede.ahtools.config.JsonFiles;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Everything the mod assumes about one server's auction house: the sell
 * command and the chat lines the server answers with. The seller, the sale
 * tracker and the chat classifier read these instead of hard coded text, so
 * a new server is a profile and not a code change.
 *
 * Three profiles exist. STANDARD is the default for new installs and covers
 * the lines every auction house needs: a sale, a listing confirmation, a full
 * listing book, a refused price, an empty hand. DONUTSMP is a preset that adds
 * the lines that were captured on that server and are specific to it: the
 * aggregate auction payout, the command cooldown and the unknown command
 * message. A custom profile is read from config/ahtools/profile.json and
 * overrides only what it sets.
 *
 * Every pattern is matched against the whole line (never "find"), and a
 * profile that lets a pattern match anywhere in a line would hand any
 * stranger who whispers a remote control, see ChatSignals. Custom patterns
 * are held to the same rule by construction.
 */
public final class ServerProfile {
    public enum Choice { STANDARD, DONUTSMP, CUSTOM }

    /** Java names, plus the leading dot Bedrock players get through Geyser. */
    private static final String PLAYER = "\\.?[A-Za-z0-9_]{1,16}";
    private static final String MONEY = "(?<money>\\$\\s?[\\d,.]+\\s*[KMB]?)";

    /** DonutSMP appends "(+$220 tax)" to the listing line since 2026-12. Optional, so older lines still match. */
    private static final String TAX = "(?:\\s*\\(\\+\\s*(?<tax>\\$\\s?[\\d,.]+\\s*[KMB]?)\\s*tax\\))?";

    private static final Map<String, String[]> REQUIRED_GROUPS = Map.of(
        "sale", new String[] {"item", "money"},
        "listed", new String[] {"qty", "item", "money"},
        "auction", new String[] {"money"},
        "cooldownSeconds", new String[] {"seconds"});

    /** What profile.json calls each signal. */
    private static final String[] KEYS = {
        "sale", "listed", "auction", "listingsFull", "invalidPrice",
        "cannotSellAir", "cooldownSeconds", "cooldownPlain", "commandUnavailable"};

    private static final String SELL_COMMAND_SLOT = "{price}";
    private static final Pattern SELL_COMMAND_SHAPE =
        Pattern.compile("^/[A-Za-z0-9_:. -]*\\{price}[A-Za-z0-9_:. -]*$");
    private static final int MAX_SELL_COMMAND_LENGTH = 100;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static final Map<String, String> STANDARD_PATTERNS = new LinkedHashMap<>();
    static {
        STANDARD_PATTERNS.put("sale", "^" + PLAYER + " bought your (?<item>.+?) for " + MONEY + "$");
        STANDARD_PATTERNS.put("listed", "^You listed (?<qty>\\d+) (?<item>.+?) for " + MONEY + TAX + "$");
        STANDARD_PATTERNS.put("listingsFull", "^You have too many listed items\\b.*$");
        STANDARD_PATTERNS.put("invalidPrice", "^(?:That is not a valid number|That price is too high)\\b.*$");
        STANDARD_PATTERNS.put("cannotSellAir", "^You cannot sell air\\b.*$");
    }

    public static final ServerProfile STANDARD = new ServerProfile(
        "standard", "Standard", "/ah sell " + SELL_COMMAND_SLOT, STANDARD_PATTERNS);

    public static final ServerProfile DONUTSMP;
    static {
        Map<String, String> extra = new LinkedHashMap<>(STANDARD_PATTERNS);
        extra.put("auction", "^You earned " + MONEY + " from auction(?: got delivered \\d+ items?)?$");
        extra.put("cooldownSeconds",
            "^You need to wait another (?<seconds>\\d+(?:\\.\\d+)?) seconds to execute a command\\b.*$");
        extra.put("cooldownPlain", "^You cannot do this right now, on cooldown\\b.*$");
        extra.put("commandUnavailable", "^This command does not exist\\b.*$");
        DONUTSMP = new ServerProfile("donutsmp", "DonutSMP", "/ah sell " + SELL_COMMAND_SLOT, extra);
    }

    private static volatile ServerProfile active = STANDARD;

    private final String id;
    private final String displayName;
    private final String sellCommandTemplate;
    private final Map<String, String> sources;
    private final Map<String, Pattern> patterns = new LinkedHashMap<>();

    private ServerProfile(String id, String displayName, String sellCommandTemplate, Map<String, String> sources) {
        this.id = id;
        this.displayName = displayName;
        this.sellCommandTemplate = sellCommandTemplate;
        this.sources = new LinkedHashMap<>(sources);
        for (Map.Entry<String, String> entry : sources.entrySet()) {
            patterns.put(entry.getKey(), Pattern.compile(entry.getValue(), Pattern.CASE_INSENSITIVE));
        }
    }

    public String id() { return id; }
    public String displayName() { return displayName; }
    public String sellCommandTemplate() { return sellCommandTemplate; }

    /** The command for one price. Only a number is ever substituted, so no text can reach the server through here. */
    public String sellCommand(long price) {
        return sellCommandTemplate.replace(SELL_COMMAND_SLOT, Long.toString(price));
    }

    /** Each of these is null when the profile has no such line. */
    public Pattern sale() { return patterns.get("sale"); }
    public Pattern listed() { return patterns.get("listed"); }
    public Pattern auction() { return patterns.get("auction"); }
    public Pattern listingsFull() { return patterns.get("listingsFull"); }
    public Pattern invalidPrice() { return patterns.get("invalidPrice"); }
    public Pattern cannotSellAir() { return patterns.get("cannotSellAir"); }
    public Pattern cooldownSeconds() { return patterns.get("cooldownSeconds"); }
    public Pattern cooldownPlain() { return patterns.get("cooldownPlain"); }
    public Pattern commandUnavailable() { return patterns.get("commandUnavailable"); }

    // The active profile. Set from the settings file and the General tab.

    public static ServerProfile active() { return active; }

    public static void activate(ServerProfile profile) {
        active = profile == null ? STANDARD : profile;
    }

    public static ServerProfile resolve(Choice choice, ServerProfile custom) {
        if (choice == Choice.DONUTSMP) return DONUTSMP;
        if (choice == Choice.CUSTOM && custom != null) return custom;
        return STANDARD;
    }

    /**
     * Which profile a settings file means. Builds before the profile existed
     * were written for one server's lines and did not save a choice, so an
     * install that already has data but no choice stays on the preset that
     * matches what it was doing. Only a fresh install gets the neutral default,
     * and a choice the player made is never overridden.
     */
    public static Choice migrate(boolean existingDataPresent, boolean choiceSaved, Choice loaded) {
        if (choiceSaved) return loaded == null ? Choice.STANDARD : loaded;
        return existingDataPresent ? Choice.DONUTSMP : Choice.STANDARD;
    }

    // Custom profiles.

    /**
     * Reads config/ahtools/profile.json. A missing file is created holding the
     * standard values, ready to edit; an existing file is never overwritten.
     * Anything unusable is reported through warn and replaced by the standard
     * value for just that field.
     */
    public static ServerProfile loadCustom(Path file, Consumer<String> warn) {
        if (!Files.exists(file)) {
            try {
                JsonFiles.writeAtomic(file, GSON.toJson(exampleJson()));
            }
            catch (IOException e) {
                warn.accept("could not write the example " + file + ": " + e.getMessage());
            }
            return fromJson(exampleJson(), STANDARD, warn);
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) throw new IllegalStateException("not a JSON object");
            return fromJson(parsed.getAsJsonObject(), STANDARD, warn);
        }
        catch (IOException | RuntimeException e) {
            warn.accept(file + " could not be read, using the standard profile: " + e.getMessage());
            return STANDARD;
        }
    }

    public static ServerProfile fromJson(JsonObject json, ServerProfile base, Consumer<String> warn) {
        String name = base.displayName;
        String command = base.sellCommandTemplate;
        Map<String, String> sources = new LinkedHashMap<>(base.sources);

        JsonElement nameElement = json.get("name");
        if (nameElement != null && nameElement.isJsonPrimitive() && !nameElement.getAsString().isBlank()) {
            name = nameElement.getAsString().strip();
        }
        else if (base == STANDARD || base == DONUTSMP) {
            name = "Custom";
        }

        JsonElement commandElement = json.get("sellCommand");
        if (commandElement != null) {
            String candidate = commandElement.isJsonPrimitive() ? commandElement.getAsString() : "";
            if (validSellCommand(candidate)) command = candidate;
            else warn.accept("sellCommand must start with / and hold {price} exactly once, using " + command);
        }

        JsonElement patternsElement = json.get("patterns");
        if (patternsElement != null && patternsElement.isJsonObject()) {
            JsonObject object = patternsElement.getAsJsonObject();
            for (String key : KEYS) {
                JsonElement element = object.get(key);
                if (element == null) continue;
                String regex = element.isJsonPrimitive() ? element.getAsString() : null;
                if (regex == null) {
                    warn.accept("pattern " + key + " must be text, keeping the standard one");
                }
                else if (regex.isBlank()) {
                    sources.remove(key);
                }
                else if (usable(key, regex, warn)) {
                    sources.put(key, regex);
                }
            }
        }
        return new ServerProfile("custom", name, command, sources);
    }

    private static boolean validSellCommand(String candidate) {
        if (candidate.length() > MAX_SELL_COMMAND_LENGTH) return false;
        if (!SELL_COMMAND_SHAPE.matcher(candidate).matches()) return false;
        return candidate.indexOf(SELL_COMMAND_SLOT) == candidate.lastIndexOf(SELL_COMMAND_SLOT);
    }

    private static boolean usable(String key, String regex, Consumer<String> warn) {
        Pattern compiled;
        try {
            compiled = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
        }
        catch (PatternSyntaxException e) {
            warn.accept("pattern " + key + " is not a valid regex (" + e.getDescription() + "), keeping the standard one");
            return false;
        }
        String[] required = REQUIRED_GROUPS.get(key);
        if (required != null) {
            for (String group : required) {
                if (!compiled.namedGroups().containsKey(group)) {
                    warn.accept("pattern " + key + " needs a (?<" + group + ">...) group, keeping the standard one");
                    return false;
                }
            }
        }
        return true;
    }

    private static JsonObject exampleJson() {
        JsonObject root = new JsonObject();
        root.addProperty("name", "My server");
        root.addProperty("sellCommand", STANDARD.sellCommandTemplate);
        JsonObject object = new JsonObject();
        for (Map.Entry<String, String> entry : STANDARD.sources.entrySet()) {
            object.addProperty(entry.getKey(), entry.getValue());
        }
        // Signals the standard profile does not set, listed so they can be filled in.
        for (String key : KEYS) {
            if (!object.has(key)) object.addProperty(key, "");
        }
        root.add("patterns", object);
        return root;
    }
}

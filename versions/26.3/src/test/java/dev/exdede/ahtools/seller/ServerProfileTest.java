package dev.exdede.ahtools.seller;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.exdede.ahtools.tracker.SaleParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ServerProfileTest {
    private final List<String> warnings = new ArrayList<>();

    @AfterEach
    void restoreActive() {
        ServerProfile.activate(ServerProfile.STANDARD);
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void theDefaultProfileIsNeutral() {
        assertEquals(ServerProfile.STANDARD, ServerProfile.active());
        assertFalse(ServerProfile.STANDARD.displayName().toLowerCase().contains("donut"));
        assertEquals("/ah sell {price}", ServerProfile.STANDARD.sellCommandTemplate());
    }

    @Test
    void standardUnderstandsTheCoreAuctionLines() {
        ServerProfile p = ServerProfile.STANDARD;
        assertEquals(SaleParser.Kind.SALE, SaleParser.parse("Olrun bought your Map for $9K", p).kind());
        assertEquals(SaleParser.Kind.LISTED, SaleParser.parse("You listed 8 Map for $ 20K", p).kind());
        assertEquals(ChatSignals.Kind.LISTINGS_FULL, ChatSignals.classify("You have too many listed items!", p));
        assertEquals(ChatSignals.Kind.INVALID_PRICE, ChatSignals.classify("That price is too high", p));
        assertEquals(ChatSignals.Kind.CANNOT_SELL_AIR, ChatSignals.classify("You cannot sell air.", p));
    }

    @Test
    void standardLeavesServerSpecificLinesToTheServerPreset() {
        ServerProfile p = ServerProfile.STANDARD;
        assertNull(SaleParser.parse("You earned $23K from auction", p));
        assertEquals(ChatSignals.Kind.NONE,
            ChatSignals.classify("You need to wait another 2.5 seconds to execute a command", p));
        assertEquals(ChatSignals.Kind.NONE, ChatSignals.classify("You cannot do this right now, on cooldown", p));
        assertEquals(ChatSignals.Kind.NONE, ChatSignals.classify("This command does not exist", p));
    }

    @Test
    void theDonutSmpPresetKeepsEveryLineTheModUsedToUnderstand() {
        ServerProfile p = ServerProfile.DONUTSMP;
        assertEquals("donutsmp", p.id());
        assertEquals(SaleParser.Kind.AUCTION, SaleParser.parse("You earned $23K from auction", p).kind());
        assertEquals(SaleParser.Kind.AUCTION,
            SaleParser.parse("You earned $23K from auction got delivered 3 items", p).kind());
        assertEquals(SaleParser.Kind.SALE, SaleParser.parse(".splxy67 bought your Map for $12K", p).kind());
        assertEquals(ChatSignals.Kind.COOLDOWN,
            ChatSignals.classify("You need to wait another 2.5 seconds to execute a command", p));
        assertEquals(50L, ChatSignals.cooldownTicks("You need to wait another 2.5 seconds to execute a command", p));
        assertEquals(ChatSignals.Kind.COOLDOWN, ChatSignals.classify("You cannot do this right now, on cooldown", p));
        assertEquals(ChatSignals.Kind.COMMAND_UNAVAILABLE, ChatSignals.classify("This command does not exist", p));
        assertEquals("/ah sell {price}", p.sellCommandTemplate());
    }

    @Test
    void theActiveProfileIsWhatTheOneArgumentCallsUse() {
        assertNull(SaleParser.parse("You earned $23K from auction"));
        ServerProfile.activate(ServerProfile.DONUTSMP);
        assertNotNull(SaleParser.parse("You earned $23K from auction"));
        ServerProfile.activate(null);
        assertEquals(ServerProfile.STANDARD, ServerProfile.active());
    }

    @Test
    void whispersStillNeverDriveAnyProfile() {
        for (ServerProfile p : List.of(ServerProfile.STANDARD, ServerProfile.DONUTSMP)) {
            assertEquals(ChatSignals.Kind.NONE,
                ChatSignals.classify("Olrun whispers to you: That price is too high", p));
            assertEquals(ChatSignals.Kind.NONE, ChatSignals.classify("Olrun: bought your Map for $1B", p));
        }
    }

    @Test
    void choicesResolveToProfiles() {
        ServerProfile custom = ServerProfile.fromJson(json("{\"name\":\"Mine\"}"), ServerProfile.STANDARD, warnings::add);
        assertEquals(ServerProfile.STANDARD, ServerProfile.resolve(ServerProfile.Choice.STANDARD, custom));
        assertEquals(ServerProfile.DONUTSMP, ServerProfile.resolve(ServerProfile.Choice.DONUTSMP, custom));
        assertEquals(custom, ServerProfile.resolve(ServerProfile.Choice.CUSTOM, custom));
        assertEquals(ServerProfile.STANDARD, ServerProfile.resolve(ServerProfile.Choice.CUSTOM, null));
        assertEquals(ServerProfile.STANDARD, ServerProfile.resolve(null, null));
    }

    // Existing installs must keep behaving exactly as before the update.

    @Test
    void anExistingInstallWithoutTheKeyMigratesToTheOldBehaviour() {
        assertEquals(ServerProfile.Choice.DONUTSMP,
            ServerProfile.migrate(true, false, ServerProfile.Choice.STANDARD));
    }

    @Test
    void aFreshInstallGetsTheNeutralDefault() {
        assertEquals(ServerProfile.Choice.STANDARD,
            ServerProfile.migrate(false, false, ServerProfile.Choice.STANDARD));
    }

    @Test
    void anExplicitChoiceIsNeverOverridden() {
        assertEquals(ServerProfile.Choice.STANDARD,
            ServerProfile.migrate(true, true, ServerProfile.Choice.STANDARD));
        assertEquals(ServerProfile.Choice.CUSTOM,
            ServerProfile.migrate(true, true, ServerProfile.Choice.CUSTOM));
    }

    // Custom profiles.

    @Test
    void aCustomProfileOverridesOnlyWhatItSets() {
        ServerProfile p = ServerProfile.fromJson(json("""
            {"name":"Market","sellCommand":"/auction sell {price}",
             "patterns":{"sale":"^(?<buyer>\\\\w+) purchased (?<item>.+?) for (?<money>\\\\$[\\\\d,.]+[KMB]?)$"}}
            """), ServerProfile.STANDARD, warnings::add);
        assertEquals("Market", p.displayName());
        assertEquals("/auction sell 500", p.sellCommand(500L));
        SaleParser.ParsedLine sale = SaleParser.parse("Olrun purchased Map for $1,500", p);
        assertNotNull(sale);
        assertEquals("Map", sale.itemName());
        assertEquals(1500L, sale.money());
        assertEquals(ChatSignals.Kind.LISTINGS_FULL, ChatSignals.classify("You have too many listed items", p));
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test
    void aBlankPatternSwitchesThatSignalOff() {
        ServerProfile p = ServerProfile.fromJson(json("{\"patterns\":{\"listingsFull\":\"\"}}"),
            ServerProfile.STANDARD, warnings::add);
        assertEquals(ChatSignals.Kind.NONE, ChatSignals.classify("You have too many listed items", p));
    }

    @Test
    void aSellCommandWithoutExactlyOnePriceSlotIsRefused() {
        for (String bad : List.of("/ah sell", "/ah sell {price} {price}", "ah sell {price}",
                "/ah sell {price}; /op me", "/ah sell {price}\n/say hi", "", "/ah sell $price")) {
            warnings.clear();
            ServerProfile p = ServerProfile.fromJson(json("{\"sellCommand\":" + new com.google.gson.JsonPrimitive(bad) + "}"),
                ServerProfile.STANDARD, warnings::add);
            assertEquals("/ah sell 7", p.sellCommand(7L), "kept the base command for: " + bad);
            assertFalse(warnings.isEmpty(), "warned for: " + bad);
        }
    }

    @Test
    void aBadPatternIsRefusedAndTheBaseOneKept() {
        ServerProfile p = ServerProfile.fromJson(json("""
            {"patterns":{"sale":"(unclosed", "listed":"^no groups here$", "invalidPrice":"^bad (?<x>"}}
            """), ServerProfile.STANDARD, warnings::add);
        assertEquals(3, warnings.size(), warnings.toString());
        assertEquals(SaleParser.Kind.SALE, SaleParser.parse("Olrun bought your Map for $9K", p).kind());
        assertEquals(SaleParser.Kind.LISTED, SaleParser.parse("You listed 8 Map for $ 20K", p).kind());
    }

    @Test
    void customPatternsAreFullMatchOnly() {
        ServerProfile p = ServerProfile.fromJson(json("""
            {"patterns":{"invalidPrice":"bad price"}}
            """), ServerProfile.STANDARD, warnings::add);
        assertEquals(ChatSignals.Kind.INVALID_PRICE, ChatSignals.classify("Bad price", p));
        assertEquals(ChatSignals.Kind.NONE, ChatSignals.classify("Olrun whispers to you: bad price", p));
    }

    @Test
    void loadCustomWritesAnEditableExampleWhenTheFileIsMissing(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("ahtools").resolve("profile.json");
        ServerProfile p = ServerProfile.loadCustom(file, warnings::add);
        assertTrue(Files.isRegularFile(file));
        assertEquals("/ah sell 3", p.sellCommand(3L));
        ServerProfile again = ServerProfile.loadCustom(file, warnings::add);
        assertEquals(SaleParser.Kind.SALE, SaleParser.parse("Olrun bought your Map for $9K", again).kind());
        assertEquals(ChatSignals.Kind.LISTINGS_FULL, ChatSignals.classify("You have too many listed items", again));
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test
    void loadCustomNeverOverwritesAnExistingFileAndSurvivesGarbage(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("profile.json");
        Files.writeString(file, "{ this is not json", StandardCharsets.UTF_8);
        ServerProfile p = ServerProfile.loadCustom(file, warnings::add);
        assertEquals("{ this is not json", Files.readString(file, StandardCharsets.UTF_8));
        assertEquals("/ah sell 3", p.sellCommand(3L));
        assertFalse(warnings.isEmpty());
    }
}

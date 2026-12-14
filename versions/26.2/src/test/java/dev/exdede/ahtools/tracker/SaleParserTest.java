package dev.exdede.ahtools.tracker;

import dev.exdede.ahtools.seller.ServerProfile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SaleParserTest {
    // These cases are the lines captured on one server, so they run against its preset.
    @BeforeEach
    void usePresetProfile() {
        ServerProfile.activate(ServerProfile.DONUTSMP);
    }

    @AfterEach
    void restoreDefaultProfile() {
        ServerProfile.activate(ServerProfile.STANDARD);
    }

    @Test
    void parsesPerListingSale() {
        SaleParser.ParsedLine p = SaleParser.parse("Lawes_gaming bought your Map for $9K");
        assertNotNull(p);
        assertEquals(SaleParser.Kind.SALE, p.kind());
        assertEquals("Map", p.itemName());
        assertEquals(9000L, p.money());
        assertEquals(0, p.quantity());
    }

    @Test
    void acceptsDotPrefixedNamesAndMultiWordItems() {
        SaleParser.ParsedLine p = SaleParser.parse(".splxy67 bought your Totem of Undying for $25.9K");
        assertNotNull(p);
        assertEquals("Totem of Undying", p.itemName());
        assertEquals(25900L, p.money());
    }

    @Test
    void parsesAuctionAggregate() {
        SaleParser.ParsedLine p = SaleParser.parse("You earned $23K from auction");
        assertNotNull(p);
        assertEquals(SaleParser.Kind.AUCTION, p.kind());
        assertNull(p.itemName());
        assertEquals(23000L, p.money());
    }

    @Test
    void parsesListingConfirmationWithQuantity() {
        SaleParser.ParsedLine p = SaleParser.parse("You listed 16 Map for $ 20K");
        assertNotNull(p);
        assertEquals(SaleParser.Kind.LISTED, p.kind());
        assertEquals("Map", p.itemName());
        assertEquals(16, p.quantity());
        assertEquals(20000L, p.money());
    }

    @Test
    void parsesListingConfirmationWithTaxSuffix() {
        // Real DonutSMP line since December 2026.
        SaleParser.ParsedLine p = SaleParser.parse("You listed 1 Map for $11K (+$220 tax)");
        assertNotNull(p);
        assertEquals(SaleParser.Kind.LISTED, p.kind());
        assertEquals("Map", p.itemName());
        assertEquals(1, p.quantity());
        assertEquals(11000L, p.money());
        assertEquals(220L, p.tax());
    }

    @Test
    void parsesListingVariants() {
        record Case(String line, String item, int qty, long money, long tax) {}
        for (Case c : new Case[] {
            new Case("You listed 3 Maps for $1.2M (+$6K tax)", "Maps", 3, 1_200_000L, 6_000L),
            new Case("You listed 1 Map for $950 (+$4.75 tax)", "Map", 1, 950L, 5L),
            new Case("You listed 1 Map for $950", "Map", 1, 950L, 0L),
            new Case("You listed 1 Map for $11K", "Map", 1, 11_000L, 0L),
            new Case("§aYou listed 1 Map for §f$11K §7(+$220 tax)", "Map", 1, 11_000L, 220L),
            new Case("You listed 2 Maps for $ 11K (+ $ 220 tax)", "Maps", 2, 11_000L, 220L),
        }) {
            SaleParser.ParsedLine p = SaleParser.parse(c.line());
            assertNotNull(p, c.line());
            assertEquals(SaleParser.Kind.LISTED, p.kind(), c.line());
            assertEquals(c.item(), p.itemName(), c.line());
            assertEquals(c.qty(), p.quantity(), c.line());
            assertEquals(c.money(), p.money(), c.line());
            assertEquals(c.tax(), p.tax(), c.line());
        }
    }

    @Test
    void aTaxSuffixOnAStrangersLineIsStillNoise() {
        assertNull(SaleParser.parse("Olrun whispers to you: You listed 1 Map for $11K (+$220 tax)"));
        assertNull(SaleParser.parse("You listed 1 Map for $11K (+$220 tax) lol"));
    }

    @Test
    void stripsColorCodesAndWhitespace() {
        SaleParser.ParsedLine p = SaleParser.parse("  §aOlrun §fbought your §eMap§f for $25.9K  ");
        assertNotNull(p);
        assertEquals(SaleParser.Kind.SALE, p.kind());
        assertEquals("Map", p.itemName());
    }

    @Test
    void ignoresEverythingElse() {
        assertNull(SaleParser.parse("Olrun: hey are you selling maps"));
        assertNull(SaleParser.parse("You have too many listed items"));
        assertNull(SaleParser.parse(""));
        assertNull(SaleParser.parse(null));
    }

    @Test
    void rejectsNonPositiveMoney() {
        assertNull(SaleParser.parse("Olrun bought your Map for $0"));
    }

    @Test
    void parsesTheAuctionLineWithADeliverySuffix() {
        SaleParser.ParsedLine p = SaleParser.parse("You earned $23K from auction got delivered 3 items");
        assertNotNull(p);
        assertEquals(SaleParser.Kind.AUCTION, p.kind());
        assertEquals(23000L, p.money());
        assertNotNull(SaleParser.parse("You earned $1.2K from auction got delivered 1 item"));
    }

    @Test
    void playerChatCannotForgeASale() {
        // A "Name: message" chat line must not pass as "Name bought your ...".
        assertNull(SaleParser.parse("Olrun: bought your Map for $1B"));
        assertNull(SaleParser.parse("[VIP] Olrun bought your Map for $1B"));
        assertNull(SaleParser.parse("Olrun whispers to you: Lawes bought your Map for $1B"));
        assertNull(SaleParser.parse("Olrun whispers to you: You earned $1B from auction"));
    }
}

package dev.exdede.ahtools.tracker;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MoneyTest {
    @Test
    void parsesPlainNumbers() {
        assertEquals(500L, Money.parse("$500"));
        assertEquals(67L, Money.parse("67"));
        assertEquals(51282707L, Money.parse("51,282,707"));
    }

    @Test
    void parsesSuffixes() {
        assertEquals(8000L, Money.parse("$8K"));
        assertEquals(25900L, Money.parse("$25.9K"));
        assertEquals(1000000L, Money.parse("$1M"));
        assertEquals(1500L, Money.parse("1.5k"));
        assertEquals(13800000L, Money.parse("~$ 13.8m"));
        assertEquals(2000000000L, Money.parse("$2B"));
    }

    @Test
    void toleratesSpacingAndCase() {
        assertEquals(6000L, Money.parse("$ 6K"));
        assertEquals(20000L, Money.parse("$ 20 K"));
    }

    @Test
    void rejectsGarbage() {
        assertThrows(IllegalArgumentException.class, () -> Money.parse(""));
        assertThrows(IllegalArgumentException.class, () -> Money.parse("$"));
        assertThrows(IllegalArgumentException.class, () -> Money.parse("free"));
        assertThrows(IllegalArgumentException.class, () -> Money.parse(null));
        assertNull(Money.parseOrNull("free"));
    }

    @Test
    void formatsForDisplay() {
        assertEquals("$500", Money.format(500L));
        assertEquals("$8K", Money.format(8000L));
        assertEquals("$25.9K", Money.format(25900L));
        assertEquals("$1.3M", Money.format(1300000L));
        assertEquals("$2.4B", Money.format(2400000000L));
        assertEquals("-$1K", Money.format(-1000L));
    }

    @Test
    void roundsUpIntoTheNextUnit() {
        assertEquals("$999.9K", Money.format(999_949L));
        assertEquals("$1M", Money.format(999_950L));
        assertEquals("$999.9M", Money.format(999_949_999L));
        assertEquals("$1B", Money.format(999_950_000L));
    }

    @Test
    void exactNeverRounds() {
        assertEquals("$15.2K", Money.exact(15_200L));
        assertEquals("$15,250", Money.exact(15_250L));
        assertEquals("$1,549,000", Money.exact(1_549_000L));
        assertEquals("-$1,001", Money.exact(-1_001L));
        for (long value : new long[] {0L, 7L, 999L, 1_001L, 15_250L, 999_950L, 1_549_000L, 2_000_000_001L}) {
            assertEquals(value, Money.parse(Money.exact(value)));
        }
    }
}

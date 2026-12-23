package dev.exdede.ahtools.gui.row;

import dev.exdede.ahtools.config.IntSetting;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SliderRowTest {
    private final IntSetting setting = new IntSetting("delay", 100, 20, 1200, "");
    private int saves;
    private final SliderRow row = new SliderRow("Delay", setting, () -> saves++);

    private void type(String text) {
        assertTrue(row.mouseClicked(5, 5, 1, 0, 0, 100));
        for (char c : text.toCharArray()) row.charTyped(c);
    }

    @Test
    void clickingElsewhereSavesTheNumberAndLetsGoOfTheKeyboard() {
        type("0");
        row.finishEditing();
        assertFalse(row.capturingInput());
        assertEquals(1000, setting.get());
        assertEquals(1, saves);
    }

    @Test
    void clickingElsewhereDropsANumberThatIsTooLong() {
        type("99999999999");
        row.finishEditing();
        assertFalse(row.capturingInput());
        assertEquals(100, setting.get());
        assertEquals(0, saves);
    }

    @Test
    void finishingARowNobodyEditedChangesNothing() {
        row.finishEditing();
        assertEquals(0, saves);
    }
}

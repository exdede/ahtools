package dev.exdede.ahtools.gui.row;

import com.mojang.blaze3d.platform.InputConstants;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextRowTest {
    private static final int ENTER = InputConstants.KEY_RETURN;

    private final List<String> committed = new ArrayList<>();
    private final TextRow row = new TextRow("Item", () -> "any item", committed::add);

    private void click() {
        assertTrue(row.mouseClicked(5, 5, 0, 0, 0, 100));
        assertTrue(row.capturingInput());
    }

    @Test
    void enterOnAnUntouchedValueClosesWithoutSaving() {
        click();
        assertTrue(row.keyPressed(ENTER));
        assertFalse(row.capturingInput());
        assertEquals(List.of(), committed);
    }

    @Test
    void enterSavesWhatWasTyped() {
        click();
        row.charTyped('s');
        row.keyPressed(ENTER);
        assertFalse(row.capturingInput());
        assertEquals(List.of("any items"), committed);
    }
}

package dev.exdede.ahtools.seller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SellCommandProfileTest {
    @AfterEach
    void restoreActive() {
        ServerProfile.activate(ServerProfile.STANDARD);
    }

    @Test
    void buildsTheActiveProfilesCommand() {
        com.google.gson.JsonObject json = com.google.gson.JsonParser
            .parseString("{\"sellCommand\":\"/auction sell {price}\"}").getAsJsonObject();
        ServerProfile.activate(ServerProfile.fromJson(json, ServerProfile.STANDARD, w -> { }));
        assertEquals("/auction sell 5000", SellCommand.sell(5000L, 100_000L));
    }

    @Test
    void stillRefusesBadPricesWhateverTheTemplate() {
        com.google.gson.JsonObject json = com.google.gson.JsonParser
            .parseString("{\"sellCommand\":\"/auction sell {price}\"}").getAsJsonObject();
        ServerProfile.activate(ServerProfile.fromJson(json, ServerProfile.STANDARD, w -> { }));
        assertThrows(IllegalArgumentException.class, () -> SellCommand.sell(0L, 100_000L));
        assertThrows(IllegalArgumentException.class, () -> SellCommand.sell(200_000L, 100_000L));
    }
}

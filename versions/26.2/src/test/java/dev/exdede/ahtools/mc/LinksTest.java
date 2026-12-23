package dev.exdede.ahtools.mc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LinksTest {
    @Test
    void discordInviteIsTheAhtoolsOne() {
        assertEquals("https://discord.gg/4VJjthpnsy", Links.DISCORD);
    }
}

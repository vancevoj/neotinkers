package neotinkers.bridge.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessagesTest {
    @Test
    void gtceuNewerThanAnyFor1211IsAGap() {
        String r = Messages.versionGap("gtceu", "[7.5.0,)", null);
        assertEquals("it needs GregTech CEu Modern 7.5.0 or newer, and the newest GregTech CEu Modern for Minecraft 1.21.1 is 7.0.2"
                + " (support for it is not planned for now)", r);
        assertTrue(Messages.versionGap("gtceu", "[7.5.3,)", "7.0.2").contains("the installed GregTech CEu Modern is 7.0.2"));
    }

    @Test
    void satisfiedOrUnknownIsNoGap() {
        assertNull(Messages.versionGap("gtceu", "[7.0.0,)", null));
        assertNull(Messages.versionGap("gtceu", "[7.5.0,)", "7.5.1"));
        assertNull(Messages.versionGap("create", "[6.0.8,6.0.9)", "6.0.10"));
        assertNull(Messages.versionGap("gtceu", "*", null));
    }

    @Test
    void versionsCompareNumerically() {
        assertTrue(Messages.compareVersions("7.10", "7.5.0") > 0);
        assertEquals(0, Messages.compareVersions("7.5", "7.5.0"));
        assertTrue(Messages.compareVersions("7.0.2-beta", "7.0.3") < 0);
    }

    @Test
    void bySkipChoiceReasons() {
        assertTrue(Messages.notSupported(java.util.List.of("ticex")).contains("AddonAPI"));
        assertTrue(Messages.notSupported(java.util.List.of("mysticalagradditions")).contains("8.0.15 or newer"));
        assertNull(Messages.notSupported(java.util.List.of("tinkers_reforged")));
    }
}

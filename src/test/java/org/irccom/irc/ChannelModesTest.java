package org.irccom.irc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelModesTest {

    @Test
    void banMaskUsesHostWhenKnown() {
        assertEquals("troll!*@example.org", ChannelModes.banMask("troll", "example.org"));
    }

    @Test
    void banMaskFallsBackToWildcardHost() {
        assertEquals("troll!*@*", ChannelModes.banMask("troll", null));
        assertEquals("troll!*@*", ChannelModes.banMask("troll", " "));
    }

    @Test
    void channelKeyValidation() {
        assertTrue(ChannelModes.isValidKey("s3cret"));
        assertFalse(ChannelModes.isValidKey(""));
        assertFalse(ChannelModes.isValidKey("two words"));
        assertFalse(ChannelModes.isValidKey("a,b"));
    }
}

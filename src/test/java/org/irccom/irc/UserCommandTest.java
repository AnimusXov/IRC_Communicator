package org.irccom.irc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserCommandTest {

    @Test
    void recognisesJoinCaseInsensitively() {
        assertEquals(UserCommand.JOIN, UserCommand.fromInput("/join #java").orElseThrow());
        assertEquals(UserCommand.JOIN, UserCommand.fromInput("/JOIN #java").orElseThrow());
    }

    @Test
    void unknownOrMalformedInputIsEmpty() {
        assertFalse(UserCommand.fromInput("/frobnicate x").isPresent());
        assertFalse(UserCommand.fromInput("/").isPresent());
        assertFalse(UserCommand.fromInput("hello").isPresent());
        assertFalse(UserCommand.fromInput(null).isPresent());
    }

    @Test
    void argumentIsTextAfterCommand() {
        assertEquals("#java", UserCommand.argumentOf("/join #java"));
        assertTrue(UserCommand.argumentOf("/join").isEmpty());
    }
}

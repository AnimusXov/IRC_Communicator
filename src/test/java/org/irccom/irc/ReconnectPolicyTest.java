package org.irccom.irc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReconnectPolicyTest {

    @Test
    void backoffDoublesUpToFiveMinutesAndResets() {
        ReconnectPolicy policy = new ReconnectPolicy();
        assertEquals(5_000, policy.nextDelayMillis());
        assertEquals(10_000, policy.nextDelayMillis());
        assertEquals(20_000, policy.nextDelayMillis());
        assertEquals(300_000, ReconnectPolicy.delayFor(10));
        assertEquals(300_000, ReconnectPolicy.delayFor(60));
        policy.connected();
        assertEquals(5_000, policy.nextDelayMillis());
    }
}

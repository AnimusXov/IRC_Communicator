package org.irccom.irc;

import org.irccom.sqlite.AuthMethod;
import org.junit.jupiter.api.Test;

import static org.irccom.irc.LoginPolicy.Decision.CONFIRM_PLAINTEXT;
import static org.irccom.irc.LoginPolicy.Decision.NO_PASSWORD;
import static org.irccom.irc.LoginPolicy.Decision.SASL_NEEDS_TLS;
import static org.irccom.irc.LoginPolicy.Decision.SEND;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LoginPolicyTest {

    @Test
    void nothingToSendWithoutPasswordOrMethod() {
        assertEquals(NO_PASSWORD, LoginPolicy.decide(AuthMethod.SERVER_PASSWORD, false, false));
        assertEquals(NO_PASSWORD, LoginPolicy.decide(AuthMethod.NONE, false, true));
    }

    @Test
    void tlsAllowsEveryMethod() {
        for (AuthMethod method : new AuthMethod[]{AuthMethod.SERVER_PASSWORD, AuthMethod.SASL_PLAIN, AuthMethod.NICKSERV}) {
            assertEquals(SEND, LoginPolicy.decide(method, true, true), method.name());
        }
    }

    @Test
    void plaintextNeedsConfirmationAndSaslNeedsTls() {
        assertEquals(CONFIRM_PLAINTEXT, LoginPolicy.decide(AuthMethod.SERVER_PASSWORD, false, true));
        assertEquals(CONFIRM_PLAINTEXT, LoginPolicy.decide(AuthMethod.NICKSERV, false, true));
        assertEquals(SASL_NEEDS_TLS, LoginPolicy.decide(AuthMethod.SASL_PLAIN, false, true));
    }
}

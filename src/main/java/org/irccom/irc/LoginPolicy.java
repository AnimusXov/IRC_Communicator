package org.irccom.irc;

import org.irccom.sqlite.AuthMethod;

/**
 * Decides whether a saved password may be sent for a server, before connecting.
 */
public final class LoginPolicy {

    public enum Decision {
        /** Nothing to send (no password, or the method is NONE). */
        NO_PASSWORD,
        /** Send it: the connection uses TLS. */
        SEND,
        /** The connection is plaintext: ask the user before sending the password. */
        CONFIRM_PLAINTEXT,
        /** SASL is only offered over TLS: ask whether to connect without logging in. */
        SASL_NEEDS_TLS
    }

    private LoginPolicy() {
    }

    public static Decision decide(AuthMethod method, boolean secure, boolean hasPassword) {
        if (method == null || method == AuthMethod.NONE || !hasPassword) {
            return Decision.NO_PASSWORD;
        }
        if (method == AuthMethod.SASL_PLAIN) {
            return secure ? Decision.SEND : Decision.SASL_NEEDS_TLS;
        }
        return secure ? Decision.SEND : Decision.CONFIRM_PLAINTEXT;
    }
}

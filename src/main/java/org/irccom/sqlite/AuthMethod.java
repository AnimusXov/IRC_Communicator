package org.irccom.sqlite;

import java.util.Locale;

/**
 * How the saved password is used when connecting. Stored by name in user.auth_method.
 */
public enum AuthMethod {
    NONE("Brak"),
    SERVER_PASSWORD("Hasło serwera (PASS)"),
    SASL_PLAIN("SASL PLAIN"),
    NICKSERV("NickServ IDENTIFY");

    private final String label;

    AuthMethod(String label) {
        this.label = label;
    }

    /** Polish label shown in the server editor. */
    public String getLabel() {
        return label;
    }

    /** Parses a stored value; unknown or missing values mean {@link #SERVER_PASSWORD} (the old behaviour). */
    public static AuthMethod fromStored(String value) {
        if (value != null) {
            try {
                return valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // fall through
            }
        }
        return SERVER_PASSWORD;
    }

    @Override
    public String toString() {
        return label;
    }
}

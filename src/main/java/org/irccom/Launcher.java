package org.irccom;

/**
 * Entry point for the shaded jar and the Windows executable.
 * <p>
 * When the main class itself extends {@link javafx.application.Application} and JavaFX
 * is loaded from the classpath (as it is in a fat jar), the Java launcher refuses to
 * start with "JavaFX runtime components are missing". Starting through a plain class
 * avoids that check.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        App.main(args);
    }
}

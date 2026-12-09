package org.irccom.logs;

/**
 * Logging options from Preferences: logging on/off (default on) and whether the server
 * tab is logged too (default off).
 */
public class LogSettings {

    public static final String ENABLED_KEY = "log.enabled";
    public static final String SERVER_TAB_KEY = "log.serverTab";

    private volatile boolean enabled;
    private volatile boolean serverTab;

    public LogSettings(boolean enabled, boolean serverTab) {
        this.enabled = enabled;
        this.serverTab = serverTab;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isServerTab() {
        return serverTab;
    }

    public void setServerTab(boolean serverTab) {
        this.serverTab = serverTab;
    }
}

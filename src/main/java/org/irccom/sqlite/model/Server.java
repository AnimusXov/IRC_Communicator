package org.irccom.sqlite.model;

public class Server {
    private int id;
    private String name;
    private String ip;
    private String port;
    private boolean secure;

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public String getPort() {
        return port;
    }

    public void setPort(String port) {
        this.port = port;
    }

    public boolean isSecure() {
        return secure;
    }

    public void setSecure(boolean secure) {
        this.secure = secure;
    }

    public Server(String name, String ip, String port) {
        this(0, name, ip, port, defaultSecure(port));
    }

    public Server(int id, String name, String ip, String port) {
        this(id, name, ip, port, defaultSecure(port));
    }

    public Server(int id, String name, String ip, String port, boolean secure) {
        this.id = id;
        this.name = name;
        this.ip = ip;
        this.port = port;
        this.secure = secure;
    }

    /** TLS default when nothing was chosen: on for 6697, the standard IRC-over-TLS port. */
    public static boolean defaultSecure(String port) {
        return port != null && port.trim().equals("6697");
    }

    /**
     * True when {@code other} is a different saved server with the same name, or with the
     * same host and port (names and hosts compared case-insensitively, ignoring
     * surrounding whitespace). Used to stop the server list from getting duplicates.
     */
    public boolean conflictsWith(Server other) {
        if (other == null || (id != 0 && id == other.id)) {
            return false;
        }
        boolean sameName = normalize(name).equalsIgnoreCase(normalize(other.name));
        boolean sameAddress = normalize(ip).equalsIgnoreCase(normalize(other.ip))
                && normalize(port).equals(normalize(other.port));
        return sameName || sameAddress;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    @Override
    public String toString() {
        return name;
    }
}

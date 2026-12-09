package org.irccom.connection;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Channel keys (+k) the user joined with or set, per connection, so channels can be
 * re-joined after a reconnect. Kept in memory only.
 */
public class ChannelKeys {

    private final Map<String, String> keys = new ConcurrentHashMap<>();

    public void remember(String channel, String key) {
        if (channel != null && key != null && !key.isEmpty()) {
            keys.put(channel.toLowerCase(Locale.ROOT), key);
        }
    }

    public void forget(String channel) {
        if (channel != null) {
            keys.remove(channel.toLowerCase(Locale.ROOT));
        }
    }

    public Optional<String> get(String channel) {
        return channel == null ? Optional.empty() : Optional.ofNullable(keys.get(channel.toLowerCase(Locale.ROOT)));
    }
}

package org.irccom.chat;

import java.util.ArrayList;
import java.util.List;

/**
 * Lines sent from the input field during this session, browsed with Up/Down.
 */
public class InputHistory {

    static final int LIMIT = 100;

    private final List<String> entries = new ArrayList<>();
    private int position = 0;
    private String draft = "";

    public void add(String line) {
        if (line != null && !line.trim().isEmpty()
                && (entries.isEmpty() || !entries.get(entries.size() - 1).equals(line))) {
            entries.add(line);
            if (entries.size() > LIMIT) {
                entries.remove(0);
            }
        }
        position = entries.size();
        draft = "";
    }

    /** Older entry (Up). {@code current} is kept as a draft when browsing starts. */
    public String previous(String current) {
        if (entries.isEmpty()) {
            return current;
        }
        if (position == entries.size()) {
            draft = current == null ? "" : current;
        }
        if (position > 0) {
            position--;
        }
        return entries.get(position);
    }

    /** Newer entry (Down); past the newest entry the draft comes back. */
    public String next() {
        if (position < entries.size() - 1) {
            position++;
            return entries.get(position);
        }
        position = entries.size();
        return draft;
    }
}

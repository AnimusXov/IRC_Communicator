package org.irccom.chat;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatHelpersTest {

    @Test
    void stripsAllFormattingCodes() {
        assertEquals("bold red plain", IrcFormatting.strip("\u0002bold\u0002 \u000304,01red\u0003 \u001D\u001Fplain\u000F"));
        assertEquals("50,5 text", IrcFormatting.strip("\u000312,0450,5 text"));
        assertEquals("x", IrcFormatting.strip("\u0003x"));
    }

    @Test
    void parsesSpans() {
        List<IrcFormatting.Span> spans = IrcFormatting.parse("a\u0002b\u000304c\u000Fd");
        assertEquals(4, spans.size());
        assertFalse(spans.get(0).bold);
        assertTrue(spans.get(1).bold);
        assertEquals(Integer.valueOf(4), spans.get(2).foreground);
        assertTrue(spans.get(2).bold);
        assertNull(spans.get(3).foreground);
        assertFalse(spans.get(3).bold);
        assertEquals("#FF0000", IrcFormatting.colorHex(4));
        assertNull(IrcFormatting.colorHex(99));
    }

    @Test
    void colourWithBackgroundAndReverse() {
        IrcFormatting.Span span = IrcFormatting.parse("\u00033,8x").get(0);
        assertEquals(Integer.valueOf(3), span.foreground);
        assertEquals(Integer.valueOf(8), span.background);
        IrcFormatting.Span reversed = IrcFormatting.parse("\u0016r").get(0);
        assertEquals(Integer.valueOf(0), reversed.foreground);
        assertEquals(Integer.valueOf(1), reversed.background);
        // a comma not followed by a digit belongs to the text
        assertEquals("a, b", IrcFormatting.strip("\u00034a, b"));
    }

    @Test
    void highlightMatchesWholeNickOnly() {
        assertTrue(Highlight.mentions("hey Kot, look", "kot"));
        assertTrue(Highlight.mentions("kot: hi", "Kot"));
        assertTrue(Highlight.mentions("\u0002kot\u0002!", "kot"));
        assertFalse(Highlight.mentions("kotlin is nice", "kot"));
        assertFalse(Highlight.mentions("kot_ is my twin", "kot"));
        assertTrue(Highlight.mentions("ping [x]", "[x]"));
        assertFalse(Highlight.mentions("anything", ""));
    }

    @Test
    void completesAndCycles() {
        NickCompleter completer = new NickCompleter();
        List<String> nicks = List.of("Alice", "albert", "bob");
        NickCompleter.Result first = completer.complete("al", 2, nicks);
        assertEquals("albert: ", first.text);
        NickCompleter.Result second = completer.complete(first.text, first.caret, nicks);
        assertEquals("Alice: ", second.text);
        NickCompleter.Result third = completer.complete(second.text, second.caret, nicks);
        assertEquals("albert: ", third.text);
    }

    @Test
    void completesInsideLineKeepingRest() {
        NickCompleter completer = new NickCompleter();
        NickCompleter.Result result = completer.complete("hi bo tail", 5, List.of("bob"));
        assertEquals("hi bob  tail", result.text);
        assertEquals(7, result.caret);
        assertNull(completer.complete("hi zz", 5, List.of("bob")));
        assertNull(completer.complete("hi ", 3, List.of("bob")));
    }

    @Test
    void historyBrowsesAndRestoresDraft() {
        InputHistory history = new InputHistory();
        history.add("one");
        history.add("two");
        history.add("two");
        assertEquals("two", history.previous("draft"));
        assertEquals("one", history.previous("two"));
        assertEquals("one", history.previous("one"));
        assertEquals("two", history.next());
        assertEquals("draft", history.next());
        assertEquals("draft", history.next());
        assertEquals("x", new InputHistory().previous("x"));
    }

    @Test
    void historyIsLimited() {
        InputHistory history = new InputHistory();
        for (int i = 0; i < InputHistory.LIMIT + 10; i++) {
            history.add("line " + i);
        }
        String oldest = null;
        for (int i = 0; i < InputHistory.LIMIT + 10; i++) {
            oldest = history.previous("");
        }
        assertEquals("line 10", oldest);
    }

    @Test
    void unreadTracking() {
        UnreadTracker tracker = new UnreadTracker();
        tracker.add("#Java", false);
        tracker.add("#java", true);
        assertEquals(2, tracker.unread("#JAVA"));
        assertTrue(tracker.mentioned("#java"));
        assertEquals(" (2)", tracker.badge("#java"));
        tracker.rename("#java", "#kotlin");
        assertEquals(0, tracker.unread("#java"));
        tracker.clear("#kotlin");
        assertEquals("", tracker.badge("#kotlin"));
    }
}

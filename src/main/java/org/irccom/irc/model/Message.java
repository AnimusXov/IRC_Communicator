package org.irccom.irc.model;

import javafx.scene.image.ImageView;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.irccom.controller.model.PrefixUser;

@Getter
@Setter
public class Message {
    private String time;
    private String nickname;
    private String message;
    private PrefixUser prefixUser;
    private ImageView image;
    boolean hasImage;
    /** How the line is rendered; see {@link Kind}. */
    private Kind kind = Kind.MESSAGE;
    /** The line mentions the user's nick. */
    private boolean highlight;
    /** Scrollback read from the log file: shown dimmed and never written to the log again. */
    private boolean fromLog;

    public enum Kind {
        /** {@code <nick> text} */
        MESSAGE,
        /** {@code * nick text} (CTCP ACTION / me) */
        ACTION,
        /** {@code -nick- text} */
        NOTICE,
        /** join/part/quit/nick/mode lines and local information */
        EVENT,
        /** someone joined ("-->" in the message view) */
        JOIN,
        /** someone left: part, quit or kick ("<--" in the message view) */
        PART
    }

    /** A line read back from a log file (already formatted, including its time). */
    public static Message fromLog(String line) {
        Message message = of(Kind.EVENT, null, line, null);
        message.setFromLog(true);
        return message;
    }

    public static Message of(Kind kind, String nickname, String text, String time) {
        Message message = new Message();
        message.setKind(kind);
        message.setNickname(nickname);
        message.setMessage(text);
        message.setTime(time);
        return message;
    }

public Message(){

}


public String getNickname() {
        return nickname;
    }

    public Message(String nickname, String message) {
        this.nickname = nickname;
        this.message = message;
    }



public Message( String message, PrefixUser prefixUser ){
	this.message = message;
	this.prefixUser = prefixUser;
}

public Message( String nickname, String message, PrefixUser prefixUser ){
	this.nickname = nickname;
	this.message = message;
	this.prefixUser = prefixUser;
}


    public Message(String message) {
        this.message = message;
    }

}

package org.irccom.controller.custom;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.irccom.chat.IrcFormatting;
import org.irccom.chat.NickColumn;
import org.irccom.controller.preset.Config;
import org.irccom.irc.model.Message;

import java.util.function.Supplier;

/**
 * One chat line in three aligned columns (monospaced font): time, nick (right-aligned,
 * fixed width, cut with "…"), a "│" divider, and the text, which wraps under the text
 * column. Joins show "-->" in green, parts/quits/kicks "<--" in red, actions "*" in
 * purple; mentions get a yellow background (CSS class {@code mention-line}).
 * Formatting codes are rendered (bold, italic, underline, foreground colours).
 */
public class MessageCell extends ListCell<Message> {

    /** Widths in pixels for 13px Consolas-like fonts. */
    private static final double TIME_WIDTH = 64;
    private static final double NICK_WIDTH = 7.4 * NickColumn.WIDTH;
    private static final double DIVIDER_WIDTH = 14;

    private final Supplier<String> ownNick;
    private final Label time = new Label();
    private final Label nick = new Label();
    private final Label divider = new Label("│");
    private final TextFlow text = new TextFlow();
    private final HBox row = new HBox(time, nick, divider, text);

    public MessageCell(Supplier<String> ownNick) {
        this.ownNick = ownNick;
        row.getStyleClass().add("chat-cell");
        row.setAlignment(Pos.TOP_LEFT);
        time.getStyleClass().add("col-time");
        time.setMinWidth(TIME_WIDTH);
        time.setPrefWidth(TIME_WIDTH);
        nick.setMinWidth(NICK_WIDTH);
        nick.setPrefWidth(NICK_WIDTH);
        nick.setMaxWidth(NICK_WIDTH);
        nick.setTextOverrun(OverrunStyle.ELLIPSIS);
        divider.getStyleClass().add("col-divider");
        divider.setMinWidth(DIVIDER_WIDTH);
        divider.setAlignment(Pos.CENTER);
        HBox.setHgrow(text, Priority.ALWAYS);
        listViewProperty().addListener((obs, oldList, list) -> {
            if (list != null) {
                text.maxWidthProperty().bind(list.widthProperty().subtract(TIME_WIDTH + NICK_WIDTH + DIVIDER_WIDTH + 40));
            }
        });
    }

    @Override
    protected void updateItem(Message item, boolean empty) {
        super.updateItem(item, empty);
        setText(null);
        getStyleClass().remove("mention-line");
        if (empty || item == null || item.getMessage() == null) {
            setGraphic(null);
            return;
        }
        text.getChildren().clear();
        nick.getStyleClass().setAll("label", "col-nick");
        if (item.isFromLog()) {
            // scrollback from the log file: one dimmed line, already formatted
            time.setText("");
            nick.setText("");
            text.getChildren().add(styled(item.getMessage(), "msg-log"));
            setGraphic(row);
            return;
        }
        time.setText(item.getTime() == null ? "" : item.getTime());
        switch (item.getKind()) {
            case JOIN:
                nick.setText("-->");
                nick.getStyleClass().add("join");
                text.getChildren().add(styled(withoutArrow(item.getMessage()), "msg-join"));
                break;
            case PART:
                nick.setText("<--");
                nick.getStyleClass().add("part");
                text.getChildren().add(styled(withoutArrow(item.getMessage()), "msg-part"));
                break;
            case EVENT:
                nick.setText("—");
                nick.getStyleClass().add("event");
                text.getChildren().add(styled(IrcFormatting.strip(item.getMessage()), "msg-event"));
                break;
            case ACTION:
                nick.setText("*");
                nick.getStyleClass().add("action");
                text.getChildren().add(styled(item.getNickname() + " ", "msg-action"));
                addFormatted(item.getMessage(), "msg-action");
                break;
            case NOTICE:
                nick.setText(NickColumn.fit("-" + item.getNickname() + "-", NickColumn.WIDTH));
                nick.getStyleClass().add("notice");
                addFormatted(item.getMessage(), null);
                break;
            default:
                if (item.getNickname() == null) {
                    nick.setText("");
                } else {
                    applyNick(item);
                }
                addFormatted(item.getMessage(), null);
                break;
        }
        if (item.isHighlight()) {
            getStyleClass().add("mention-line");
        }
        Object graphic = row;
        if (item.isHasImage() && item.getImage() != null) {
            setGraphic(new VBox(row, item.getImage()));
        } else {
            setGraphic((HBox) graphic);
        }
    }

    private void applyNick(Message item) {
        char prefix = item.getPrefixUser() == null ? ' ' : item.getPrefixUser().getPrefix();
        String shown = (prefix == ' ' ? "" : String.valueOf(prefix)) + item.getNickname();
        nick.setText(NickColumn.fit(shown, NickColumn.WIDTH));
        nick.setStyle("");
        if (item.getNickname().equalsIgnoreCase(ownNick.get())) {
            nick.getStyleClass().add("own");
        } else {
            // other nicks keep the configurable per-prefix colours
            String colour = Config.userColorMap.get(prefix);
            if (colour != null) {
                nick.setStyle("-fx-text-fill: " + colour + ";");
            }
        }
    }

    private static String withoutArrow(String message) {
        String stripped = IrcFormatting.strip(message);
        return stripped.startsWith("→ ") || stripped.startsWith("← ") ? stripped.substring(2) : stripped;
    }

    private void addFormatted(String message, String styleClass) {
        for (IrcFormatting.Span span : IrcFormatting.parse(message)) {
            Text node = styled(span.text, styleClass);
            StringBuilder style = new StringBuilder();
            String colour = IrcFormatting.colorHex(span.foreground);
            if (colour != null) {
                style.append("-fx-fill: ").append(colour).append(';');
            }
            if (span.bold) {
                style.append("-fx-font-weight: bold;");
            }
            if (span.italic) {
                style.append("-fx-font-style: italic;");
            }
            node.setStyle(style.toString());
            node.setUnderline(span.underline);
            text.getChildren().add(node);
        }
    }

    private static Text styled(String value, String styleClass) {
        Text node = new Text(value);
        node.getStyleClass().add("msg");
        if (styleClass != null) {
            node.getStyleClass().add(styleClass);
        }
        return node;
    }
}

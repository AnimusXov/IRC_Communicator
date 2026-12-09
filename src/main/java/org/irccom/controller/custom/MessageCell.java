package org.irccom.controller.custom;

import com.jfoenix.controls.JFXListCell;
import javafx.scene.Node;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.irccom.chat.IrcFormatting;
import org.irccom.controller.preset.Config;
import org.irccom.irc.model.Message;

/**
 * Renders one chat line: time, sender (depending on {@link Message.Kind}), the text with
 * mIRC formatting (bold, italic, underline, foreground colours; background colours are
 * not drawn), an optional image preview, and a yellow background for highlights.
 */
public class MessageCell extends JFXListCell<Message> {

    private static final String HIGHLIGHT_STYLE = "-fx-background-color: #fff59d;";

    @Override
    public void updateItem(Message item, boolean empty) {
        super.updateItem(item, empty);
        setText(null);
        if (empty || item == null || item.getMessage() == null) {
            setGraphic(null);
            setStyle("");
            return;
        }
        if (item.isFromLog()) {
            // scrollback from the log file: one dimmed line, already formatted
            setGraphic(new TextFlow(styled(item.getMessage(), "-fx-fill: #9e9e9e;")));
            setStyle("");
            return;
        }
        TextFlow flow = new TextFlow();
        if (item.getTime() != null) {
            flow.getChildren().add(styled(item.getTime() + " ", "-fx-fill: #757575;"));
        }
        switch (item.getKind()) {
            case EVENT:
                flow.getChildren().add(styled(IrcFormatting.strip(item.getMessage()), "-fx-fill: #616161; -fx-font-style: italic;"));
                break;
            case ACTION:
                flow.getChildren().add(styled("* " + item.getNickname() + " ", "-fx-fill: #8e24aa; -fx-font-weight: bold;"));
                addFormatted(flow, item.getMessage());
                break;
            case NOTICE:
                flow.getChildren().add(styled("-" + item.getNickname() + "- ", "-fx-fill: #8d6e63; -fx-font-weight: bold;"));
                addFormatted(flow, item.getMessage());
                break;
            default:
                if (item.getNickname() != null) {
                    flow.getChildren().add(nickname(item));
                }
                addFormatted(flow, item.getMessage());
                break;
        }
        Node graphic = flow;
        if (item.isHasImage() && item.getImage() != null) {
            graphic = new VBox(flow, item.getImage());
        }
        setGraphic(graphic);
        setStyle(item.isHighlight() ? HIGHLIGHT_STYLE : "");
    }

    private static Text nickname(Message item) {
        if (item.getPrefixUser() == null) {
            return styled("<" + item.getNickname() + "> ", "-fx-fill: #2196f3; -fx-font-weight: bold;");
        }
        char prefix = item.getPrefixUser().getPrefix();
        String colour = Config.userColorMap.get(prefix);
        if (prefix == ' ') {
            return styled("<" + item.getNickname() + "> ", "-fx-fill: " + colour + ";");
        }
        return styled("<" + prefix + item.getNickname() + "> ", "-fx-fill: " + colour + "; -fx-font-weight: bold;");
    }

    private static void addFormatted(TextFlow flow, String text) {
        for (IrcFormatting.Span span : IrcFormatting.parse(text)) {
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
            Text node = styled(span.text, style.toString());
            node.setUnderline(span.underline);
            flow.getChildren().add(node);
        }
    }

    private static Text styled(String text, String style) {
        Text node = new Text(text);
        node.setStyle(style);
        return node;
    }
}

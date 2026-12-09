package org.irccom.helper;

import javafx.scene.Scene;
import jfxtras.styles.jmetro.JMetro;
import jfxtras.styles.jmetro.Style;

/**
 * Applies the JMetro theme to a whole scene.
 * <p>
 * JMetro is added as a scene stylesheet. The project's own stylesheets are attached to
 * individual nodes in the FXML files, and node stylesheets take precedence over scene
 * stylesheets, so the custom colours still apply on top of the theme. A few rules that
 * JMetro sets scene-wide (button text, menu bar labels, field borders) are restored by
 * {@value #OVERRIDES}, which is loaded after the theme.
 */
public final class Theme {

    /** The custom CSS uses light backgrounds (white lists, #fafafa fields). */
    public static final Style STYLE = Style.LIGHT;

    private Theme() {
    }

    private static final String OVERRIDES = "/stylesheet/theme-overrides.css";

    public static Scene apply(Scene scene) {
        if (scene != null) {
            JMetro jMetro = new JMetro(scene, STYLE);
            // must be added after the scene is set, JMetro throws otherwise
            jMetro.getOverridingStylesheets().add(Theme.class.getResource(OVERRIDES).toExternalForm());
        }
        return scene;
    }
}

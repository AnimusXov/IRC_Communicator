package org.irccom.controller.factory;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;

/**
 * Builds inline previews for image links posted in chat.
 * <p>
 * Note: previews are fetched automatically, so every http(s) link posted in a joined
 * channel causes a request from this machine to that host.
 */
public class MessageCompomentFactory{

private static final int TIMEOUT_MS = 5000;
private static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;

public ImageView getImageFromWeb( String url) throws IOException{
	URLConnection connection = new URL(url).openConnection();
	connection.setConnectTimeout(TIMEOUT_MS);
	connection.setReadTimeout(TIMEOUT_MS);
	connection.addRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 6.1; WOW64; rv:25.0) Gecko/20100101 Firefox/25.0");
	String contentType = connection.getContentType();
	if ( contentType == null
			     || !(contentType.startsWith("image/png") || contentType.startsWith("image/jpeg"))
			     || connection.getContentLengthLong() > MAX_IMAGE_BYTES ) {
		return null;
	}
	Image image;
	try ( InputStream in = connection.getInputStream() ) {
		image = new Image(in);
	}
	if ( image.isError() ) {
		return null;
	}
	ImageView imageView = new ImageView();
	imageView.setSmooth(false);
	imageView.setPreserveRatio(true);
	imageView.setFitWidth(400);
	imageView.setFitHeight(200);
	imageView.setImage(image);
	return imageView;
}

}

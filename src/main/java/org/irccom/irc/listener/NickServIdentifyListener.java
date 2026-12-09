package org.irccom.irc.listener;

import net.engio.mbassy.listener.Handler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.kitteh.irc.client.library.event.client.ClientNegotiationCompleteEvent;

/**
 * Sends {@code IDENTIFY <password>} to NickServ once the connection is registered
 * (also after every automatic reconnect).
 */
public class NickServIdentifyListener {

    private static final Logger logger = LogManager.getLogger(NickServIdentifyListener.class);

    private final String password;

    public NickServIdentifyListener(String password) {
        this.password = password;
    }

    @Handler
    public void onConnected(ClientNegotiationCompleteEvent event) {
        logger.info("Identifying to NickServ");
        event.getClient().sendMessage("NickServ", "IDENTIFY " + password);
    }
}

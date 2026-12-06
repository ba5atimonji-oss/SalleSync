package salles.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;

import salles.common.Config;

/**
 * Thread client TCP : se connecte au hub, s'identifie, puis écoute les notifications.
 * Si la connexion tombe, il réessaie toutes les 3 secondes.
 */
public class NotificationListener extends Thread {

    public interface Handler {
        void onMessage(String line);
    }

    private final String host;
    private final String user;
    private final Handler handler;
    private volatile boolean running = true;

    public NotificationListener(String host, String user, Handler handler) {
        super("notifications");
        setDaemon(true);
        this.host = host;
        this.user = user;
        this.handler = handler;
    }

    public void arreter() {
        running = false;
    }

    @Override
    public void run() {
        boolean wasConnected = true; // pour ne pas afficher l'erreur en boucle
        while (running) {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(host, Config.TCP_PORT), 2000);
                PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
                out.println("HELLO|" + user);
                handler.onMessage("SYS|Notifications en direct activées");
                wasConnected = true;

                String line;
                while (running && (line = in.readLine()) != null) {
                    handler.onMessage(line);
                }
            } catch (IOException e) {
                // on retente plus bas
            }
            if (wasConnected && running) {
                handler.onMessage("SYS|Connexion aux notifications perdue, nouvelle tentative...");
                wasConnected = false;
            }
            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }
}

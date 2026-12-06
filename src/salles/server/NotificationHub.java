package salles.server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Serveur TCP qui pousse les notifications en temps réel aux clients connectés.
 * Protocole (texte, une ligne par message) :
 *   client -> serveur : HELLO|nom
 *   serveur -> client : INFO|texte   (pour tout le monde)
 *                       PRIVATE|texte (pour un seul utilisateur)
 */
public class NotificationHub {

    private static class Conn {
        final Socket socket;
        final PrintWriter out;
        volatile String user = "?";

        Conn(Socket socket) throws IOException {
            this.socket = socket;
            this.out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
        }
    }

    private final int port;
    private final List<Conn> clients = new CopyOnWriteArrayList<Conn>();

    public NotificationHub(int port) {
        this.port = port;
    }

    public void start() throws IOException {
        final ServerSocket server = new ServerSocket(port);
        Thread acceptor = new Thread(new Runnable() {
            public void run() {
                while (true) {
                    try {
                        Socket s = server.accept();
                        Conn c = new Conn(s);
                        clients.add(c);
                        Thread t = new Thread(new Handler(c), "client-" + s.getPort());
                        t.setDaemon(true);
                        t.start();
                    } catch (IOException e) {
                        System.err.println("accept : " + e.getMessage());
                    }
                }
            }
        }, "tcp-acceptor");
        acceptor.setDaemon(true);
        acceptor.start();
    }

    private class Handler implements Runnable {
        private final Conn conn;

        Handler(Conn conn) {
            this.conn = conn;
        }

        public void run() {
            try {
                BufferedReader in = new BufferedReader(new InputStreamReader(conn.socket.getInputStream(), "UTF-8"));
                String line;
                while ((line = in.readLine()) != null) {
                    if (line.startsWith("HELLO|")) {
                        conn.user = line.substring(6).trim();
                        ServerApp.log(conn.user + " connecté (" + clients.size() + " client(s))");
                        broadcast("INFO|" + conn.user + " s'est connecté");
                    }
                }
            } catch (IOException e) {
                // le client est parti brutalement, on nettoie juste en dessous
            } finally {
                clients.remove(conn);
                try {
                    conn.socket.close();
                } catch (IOException ignored) {
                }
                ServerApp.log(conn.user + " déconnecté");
                broadcast("INFO|" + conn.user + " s'est déconnecté");
            }
        }
    }

    public void broadcast(String message) {
        for (Conn c : clients) {
            send(c, message);
        }
    }

    public void sendTo(String user, String message) {
        for (Conn c : clients) {
            if (c.user.equalsIgnoreCase(user)) {
                send(c, message);
            }
        }
    }

    private void send(Conn c, String message) {
        synchronized (c) {
            c.out.println(message);
            if (c.out.checkError()) {
                clients.remove(c);
            }
        }
    }

    public int clientCount() {
        return clients.size();
    }
}

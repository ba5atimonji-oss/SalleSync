package salles.client;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.Charset;

import salles.common.Config;

/**
 * Envoie une sonde UDP (PING) au serveur toutes les 3 secondes et mesure le temps de réponse.
 */
public class ServerProbe extends Thread {

    public interface Listener {
        void onStatus(boolean up, long millis, int reservations, int clients);
    }

    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final String host;
    private final Listener listener;
    private volatile boolean running = true;

    public ServerProbe(String host, Listener listener) {
        super("udp-probe");
        setDaemon(true);
        this.host = host;
        this.listener = listener;
    }

    public void arreter() {
        running = false;
    }

    @Override
    public void run() {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(1000);
            InetAddress address = InetAddress.getByName(host);
            byte[] ping = "PING".getBytes(UTF8);

            while (running) {
                long t0 = System.currentTimeMillis();
                try {
                    socket.send(new DatagramPacket(ping, ping.length, address, Config.UDP_PORT));
                    byte[] buf = new byte[256];
                    DatagramPacket rep = new DatagramPacket(buf, buf.length);
                    socket.receive(rep);
                    String[] parts = new String(rep.getData(), 0, rep.getLength(), UTF8).split("\\|");
                    listener.onStatus(true, System.currentTimeMillis() - t0,
                            Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                } catch (SocketTimeoutException e) {
                    listener.onStatus(false, 0, 0, 0);
                }
                Thread.sleep(3000);
            }
        } catch (IOException e) {
            listener.onStatus(false, 0, 0, 0);
        } catch (InterruptedException e) {
            // arrêt
        }
    }
}

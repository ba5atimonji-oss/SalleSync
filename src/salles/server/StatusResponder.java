package salles.server;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.nio.charset.Charset;

/**
 * Répond aux sondes UDP (PING) des clients pour qu'ils sachent si le serveur est en vie.
 */
public class StatusResponder implements Runnable {

    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final int port;
    private final ReservationServiceImpl service;
    private final NotificationHub hub;

    public StatusResponder(int port, ReservationServiceImpl service, NotificationHub hub) {
        this.port = port;
        this.service = service;
        this.hub = hub;
    }

    public void start() {
        Thread t = new Thread(this, "udp-status");
        t.setDaemon(true);
        t.start();
    }

    public void run() {
        try (DatagramSocket socket = new DatagramSocket(port)) {
            byte[] buf = new byte[256];
            while (true) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                socket.receive(p);
                String msg = new String(p.getData(), 0, p.getLength(), UTF8);
                if (msg.startsWith("PING")) {
                    byte[] rep = ("PONG|" + service.countReservations() + "|" + hub.clientCount()).getBytes(UTF8);
                    socket.send(new DatagramPacket(rep, rep.length, p.getAddress(), p.getPort()));
                }
            }
        } catch (IOException e) {
            System.err.println("UDP : " + e.getMessage());
        }
    }
}

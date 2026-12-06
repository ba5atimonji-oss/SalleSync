package salles.server;

import java.io.File;
import java.net.InetAddress;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.text.SimpleDateFormat;
import java.util.Date;

import salles.common.Config;

/**
 * Lancement du serveur : registre RMI + hub TCP (notifications) + répondeur UDP.
 * Usage : java salles.server.ServerApp [adresse_ip_du_serveur]
 */
public class ServerApp {

    public static void log(String msg) {
        System.out.println("[" + new SimpleDateFormat("HH:mm:ss").format(new Date()) + "] " + msg);
    }

    public static void main(String[] args) {
        try {
            if (args.length > 0) {
                // nécessaire si les clients sont sur d'autres machines
                System.setProperty("java.rmi.server.hostname", args[0]);
            }

            NotificationHub hub = new NotificationHub(Config.TCP_PORT);
            ReservationServiceImpl service = new ReservationServiceImpl(new File("data/reservations.dat"), hub);

            Registry registry = LocateRegistry.createRegistry(Config.RMI_PORT);
            registry.rebind(Config.SERVICE_NAME, service);

            hub.start();
            new StatusResponder(Config.UDP_PORT, service, hub).start();

            log("Serveur démarré sur " + InetAddress.getLocalHost().getHostAddress());
            log("RMI " + Config.RMI_PORT + " | TCP " + Config.TCP_PORT + " | UDP " + Config.UDP_PORT);
            log("Ctrl+C pour arrêter");
        } catch (Exception e) {
            System.err.println("Erreur au démarrage : " + e);
            e.printStackTrace();
            System.exit(1);
        }
    }
}

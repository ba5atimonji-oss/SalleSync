package salles.client;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.GridLayout;

import salles.common.Config;
import salles.common.ReservationService;

/**
 * Usage : java salles.client.ClientApp [serveur] [nom]
 */
public class ClientApp {

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        final String[] infos = new String[] { args.length > 0 ? args[0] : "localhost", args.length > 1 ? args[1] : "" };

        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                if (infos[1].isEmpty() && !demanderIdentite(infos)) {
                    System.exit(0);
                }
                connecter(infos[0], infos[1]);
            }
        });
    }

    private static boolean demanderIdentite(String[] infos) {
        JTextField nom = new JTextField(infos[1]);
        JTextField serveur = new JTextField(infos[0]);
        JPanel p = new JPanel(new GridLayout(0, 1, 4, 4));
        p.add(new JLabel("Votre nom :"));
        p.add(nom);
        p.add(new JLabel("Adresse du serveur :"));
        p.add(serveur);
        int rep = JOptionPane.showConfirmDialog(null, p, "SalleSync - Connexion",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (rep != JOptionPane.OK_OPTION || nom.getText().trim().isEmpty()) {
            return false;
        }
        infos[0] = serveur.getText().trim().isEmpty() ? "localhost" : serveur.getText().trim();
        infos[1] = nom.getText().trim();
        return true;
    }

    private static void connecter(String host, String user) {
        try {
            Registry registry = LocateRegistry.getRegistry(host, Config.RMI_PORT);
            ReservationService service = (ReservationService) registry.lookup(Config.SERVICE_NAME);
            new MainFrame(service, host, user).setVisible(true);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null,
                    "Impossible de joindre le serveur " + host + " :\n" + e.getMessage()
                            + "\n\nLe serveur est-il démarré ?",
                    "Erreur de connexion", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }
}

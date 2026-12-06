package salles.client;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.rmi.RemoteException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

import salles.common.Config;
import salles.common.Reservation;
import salles.common.ReservationException;
import salles.common.ReservationService;
import salles.common.Room;
import salles.common.WaitingEntry;

public class MainFrame extends JFrame {

    private interface Action {
        void run() throws Exception;
    }

    private final ReservationService service;
    private final String user;

    private List<Room> rooms = new ArrayList<Room>();
    private Reservation[][] cells = new Reservation[0][0];
    private List<Reservation> mine = new ArrayList<Reservation>();
    private List<WaitingEntry> myWaiting = new ArrayList<WaitingEntry>();

    private final JComboBox<String> dateBox = new JComboBox<String>();
    private final JLabel roomInfo = new JLabel(" ");
    private final JLabel statusLabel = new JLabel("Serveur : ...");
    private final JTextArea log = new JTextArea(6, 40);
    private final DefaultListModel<Reservation> mineModel = new DefaultListModel<Reservation>();
    private final DefaultListModel<WaitingEntry> waitingModel = new DefaultListModel<WaitingEntry>();
    private final JList<Reservation> mineList = new JList<Reservation>(mineModel);
    private final JList<WaitingEntry> waitingList = new JList<WaitingEntry>(waitingModel);
    private final JTable grid = new JTable();

    private final AbstractTableModel gridModel = new AbstractTableModel() {
        public int getRowCount() {
            return rooms.size();
        }

        public int getColumnCount() {
            return 1 + Config.CLOSE_HOUR - Config.OPEN_HOUR;
        }

        @Override
        public String getColumnName(int c) {
            return c == 0 ? "Salle" : (Config.OPEN_HOUR + c - 1) + "h";
        }

        public Object getValueAt(int r, int c) {
            if (c == 0) {
                return rooms.get(r).getName();
            }
            return cells.length > r ? cells[r][c - 1] : null;
        }
    };

    public MainFrame(ReservationService service, String host, String user) {
        super("SalleSync - " + user);
        this.service = service;
        this.user = user;

        buildUi();
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1120, 660);
        setLocationRelativeTo(null);

        // les deux threads réseau : notifications TCP et sonde UDP
        new NotificationListener(host, user, new NotificationListener.Handler() {
            public void onMessage(final String line) {
                SwingUtilities.invokeLater(new Runnable() {
                    public void run() {
                        onNotification(line);
                    }
                });
            }
        }).start();

        new ServerProbe(host, new ServerProbe.Listener() {
            public void onStatus(final boolean up, final long ms, final int nbRes, final int nbClients) {
                SwingUtilities.invokeLater(new Runnable() {
                    public void run() {
                        if (up) {
                            statusLabel.setForeground(new Color(30, 120, 50));
                            statusLabel.setText("Serveur en ligne (" + ms + " ms) - " + nbClients
                                    + " utilisateur(s) connecté(s), " + nbRes + " réservation(s)");
                        } else {
                            statusLabel.setForeground(new Color(170, 30, 30));
                            statusLabel.setText("Serveur injoignable");
                        }
                    }
                });
            }
        }).start();

        loadRooms();
    }

    // ---------- construction de l'interface ----------

    private void buildUi() {
        LocalDate today = LocalDate.now();
        for (int i = 0; i < 14; i++) {
            dateBox.addItem(today.plusDays(i).toString());
        }
        dateBox.addActionListener(e -> refresh());

        JButton refreshBtn = new JButton("Actualiser");
        refreshBtn.addActionListener(e -> refresh());

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        top.add(new JLabel("Date :"));
        top.add(dateBox);
        top.add(refreshBtn);
        top.add(roomInfo);

        grid.setModel(gridModel);
        grid.setRowHeight(38);
        grid.setCellSelectionEnabled(true);
        grid.getSelectionModel().setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        grid.getColumnModel().getSelectionModel().setSelectionMode(ListSelectionModel.SINGLE_INTERVAL_SELECTION);
        grid.getTableHeader().setReorderingAllowed(false);
        grid.setDefaultRenderer(Object.class, new CellRenderer());
        grid.getSelectionModel().addListSelectionListener(e -> updateRoomInfo());
        setColumnWidths();

        JButton reserveBtn = new JButton("Réserver la sélection");
        reserveBtn.addActionListener(e -> reserve());
        JButton waitBtn = new JButton("Liste d'attente");
        waitBtn.addActionListener(e -> joinWaiting());
        JLabel hint = new JLabel("Sélectionnez des cases d'une même salle (glisser pour plusieurs heures).");
        hint.setForeground(Color.GRAY);

        JPanel gridButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        gridButtons.add(reserveBtn);
        gridButtons.add(waitBtn);
        gridButtons.add(hint);

        JPanel center = new JPanel(new BorderLayout());
        center.add(new JScrollPane(grid), BorderLayout.CENTER);
        center.add(gridButtons, BorderLayout.SOUTH);

        // panneau de droite
        JButton cancelBtn = new JButton("Annuler");
        cancelBtn.addActionListener(e -> cancelSelected());
        JButton leaveBtn = new JButton("Quitter l'attente");
        leaveBtn.addActionListener(e -> leaveWaiting());

        JPanel mineBox = new JPanel(new BorderLayout(0, 4));
        mineBox.setBorder(BorderFactory.createTitledBorder("Mes réservations"));
        mineBox.add(new JScrollPane(mineList), BorderLayout.CENTER);
        mineBox.add(cancelBtn, BorderLayout.SOUTH);

        JPanel waitBox = new JPanel(new BorderLayout(0, 4));
        waitBox.setBorder(BorderFactory.createTitledBorder("Mes attentes"));
        waitBox.add(new JScrollPane(waitingList), BorderLayout.CENTER);
        waitBox.add(leaveBtn, BorderLayout.SOUTH);

        JPanel right = new JPanel(new java.awt.GridLayout(2, 1, 0, 8));
        right.setPreferredSize(new Dimension(300, 100));
        right.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        right.add(mineBox);
        right.add(waitBox);

        log.setEditable(false);
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane logScroll = new JScrollPane(log);
        logScroll.setBorder(BorderFactory.createTitledBorder("Notifications"));
        logScroll.setPreferredSize(new Dimension(100, 150));

        statusLabel.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(logScroll, BorderLayout.CENTER);
        bottom.add(statusLabel, BorderLayout.SOUTH);

        JPanel root = new JPanel(new BorderLayout());
        root.add(top, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(right, BorderLayout.EAST);
        root.add(bottom, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void setColumnWidths() {
        grid.getColumnModel().getColumn(0).setPreferredWidth(150);
        for (int c = 1; c < grid.getColumnCount(); c++) {
            grid.getColumnModel().getColumn(c).setPreferredWidth(68);
        }
    }

    private class CellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus, int row, int col) {
            super.getTableCellRendererComponent(t, "", false, false, row, col);
            setHorizontalAlignment(SwingConstants.CENTER);
            setFont(getFont().deriveFont(Font.PLAIN, 11f));

            if (col == 0) {
                setText(String.valueOf(value));
                setHorizontalAlignment(SwingConstants.LEFT);
                setBackground(new Color(243, 245, 248));
                setForeground(new Color(31, 58, 95));
                setFont(getFont().deriveFont(Font.BOLD, 12f));
            } else if (value instanceof Reservation) {
                Reservation r = (Reservation) value;
                setText(r.getUser());
                if (r.getUser().equalsIgnoreCase(user)) {
                    setBackground(new Color(31, 58, 95));
                    setForeground(Color.WHITE);
                } else {
                    setBackground(new Color(232, 200, 200));
                    setForeground(new Color(60, 20, 20));
                }
            } else {
                setBackground(new Color(236, 246, 236));
            }
            if (selected && col > 0) {
                setBackground(new Color(255, 232, 140));
                setForeground(Color.BLACK);
            }
            setBorder(BorderFactory.createMatteBorder(0, 0, 1, 1, new Color(210, 214, 220)));
            return this;
        }
    }

    // ---------- appels RMI (toujours hors du thread graphique) ----------

    private void background(final Action action, final Runnable then) {
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                action.run();
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    if (then != null) {
                        then.run();
                    }
                } catch (ExecutionException e) {
                    showError(e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void showError(Throwable t) {
        String msg;
        String title = "Erreur";
        if (t instanceof ReservationException) {
            msg = t.getMessage();
            title = "Action impossible";
        } else if (t instanceof RemoteException) {
            msg = "Le serveur ne répond pas. Réessayez dans un instant.";
        } else {
            msg = String.valueOf(t);
        }
        JOptionPane.showMessageDialog(this, msg, title, JOptionPane.WARNING_MESSAGE);
    }

    private void loadRooms() {
        final List<Room> loaded = new ArrayList<Room>();
        background(new Action() {
            public void run() throws Exception {
                loaded.addAll(service.listRooms());
            }
        }, new Runnable() {
            public void run() {
                rooms = loaded;
                refresh();
            }
        });
    }

    private String selectedDate() {
        return (String) dateBox.getSelectedItem();
    }

    private void refresh() {
        if (rooms.isEmpty()) {
            return;
        }
        final String date = selectedDate();
        final List<Reservation> day = new ArrayList<Reservation>();
        final List<Reservation> mineTmp = new ArrayList<Reservation>();
        final List<WaitingEntry> waitTmp = new ArrayList<WaitingEntry>();
        background(new Action() {
            public void run() throws Exception {
                day.addAll(service.getReservations(date));
                mineTmp.addAll(service.getUserReservations(user));
                waitTmp.addAll(service.getUserWaiting(user));
            }
        }, new Runnable() {
            public void run() {
                Reservation[][] c = new Reservation[rooms.size()][Config.CLOSE_HOUR - Config.OPEN_HOUR];
                for (Reservation r : day) {
                    for (int i = 0; i < rooms.size(); i++) {
                        if (rooms.get(i).getId() == r.getRoomId()) {
                            for (int h = r.getStartHour(); h < r.getEndHour(); h++) {
                                c[i][h - Config.OPEN_HOUR] = r;
                            }
                        }
                    }
                }
                cells = c;
                mine = mineTmp;
                myWaiting = waitTmp;
                mineModel.clear();
                for (Reservation r : mineTmp) {
                    mineModel.addElement(r);
                }
                waitingModel.clear();
                for (WaitingEntry w : waitTmp) {
                    waitingModel.addElement(w);
                }
                gridModel.fireTableDataChanged();
                setColumnWidths();
            }
        });
    }

    // renvoie {indexSalle, heureDébut, heureFin} ou null
    private int[] selection() {
        int row = grid.getSelectedRow();
        int[] cols = grid.getSelectedColumns();
        if (row < 0 || cols.length == 0) {
            return null;
        }
        int min = Integer.MAX_VALUE;
        int max = -1;
        for (int c : cols) {
            if (c >= 1) {
                min = Math.min(min, c);
                max = Math.max(max, c);
            }
        }
        if (max < 0) {
            return null;
        }
        return new int[] { row, Config.OPEN_HOUR + min - 1, Config.OPEN_HOUR + max };
    }

    private void updateRoomInfo() {
        int row = grid.getSelectedRow();
        if (row >= 0 && row < rooms.size()) {
            Room r = rooms.get(row);
            roomInfo.setText(r.getName() + " : " + r.getCapacity() + " places - " + r.getDescription());
        }
    }

    private void reserve() {
        final int[] sel = selection();
        if (sel == null) {
            JOptionPane.showMessageDialog(this, "Sélectionnez d'abord un ou plusieurs créneaux dans la grille.");
            return;
        }
        final Room room = rooms.get(sel[0]);
        final String date = selectedDate();
        background(new Action() {
            public void run() throws Exception {
                service.reserve(user, room.getId(), date, sel[1], sel[2]);
            }
        }, new Runnable() {
            public void run() {
                refresh();
            }
        });
    }

    private void joinWaiting() {
        final int[] sel = selection();
        if (sel == null) {
            JOptionPane.showMessageDialog(this, "Sélectionnez le créneau occupé que vous souhaitez obtenir.");
            return;
        }
        final Room room = rooms.get(sel[0]);
        final String date = selectedDate();
        final int[] position = new int[1];
        background(new Action() {
            public void run() throws Exception {
                position[0] = service.joinWaitingList(user, room.getId(), date, sel[1], sel[2]);
            }
        }, new Runnable() {
            public void run() {
                JOptionPane.showMessageDialog(MainFrame.this,
                        "Vous êtes en position " + position[0] + ". Vous serez prévenu(e) dès que le créneau se libère.");
                refresh();
            }
        });
    }

    private void cancelSelected() {
        final Reservation r = mineList.getSelectedValue();
        if (r == null) {
            JOptionPane.showMessageDialog(this, "Choisissez une réservation dans la liste.");
            return;
        }
        int ok = JOptionPane.showConfirmDialog(this, "Annuler " + r + " ?", "Confirmation", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) {
            return;
        }
        background(new Action() {
            public void run() throws Exception {
                service.cancel(user, r.getId());
            }
        }, new Runnable() {
            public void run() {
                refresh();
            }
        });
    }

    private void leaveWaiting() {
        final WaitingEntry w = waitingList.getSelectedValue();
        if (w == null) {
            return;
        }
        background(new Action() {
            public void run() throws Exception {
                service.leaveWaitingList(user, w.getId());
            }
        }, new Runnable() {
            public void run() {
                refresh();
            }
        });
    }

    // ---------- notifications TCP ----------

    private void onNotification(String line) {
        String time = new SimpleDateFormat("HH:mm:ss").format(new Date());
        int i = line.indexOf('|');
        String type = i > 0 ? line.substring(0, i) : "INFO";
        String text = i > 0 ? line.substring(i + 1) : line;

        if ("PRIVATE".equals(type)) {
            log.append("[" + time + "] >>> " + text + "\n");
            Toolkit.getDefaultToolkit().beep();
            JOptionPane.showMessageDialog(this, text, "Liste d'attente", JOptionPane.INFORMATION_MESSAGE);
        } else {
            log.append("[" + time + "] " + text + "\n");
        }
        log.setCaretPosition(log.getDocument().getLength());

        if (!"SYS".equals(type)) {
            refresh(); // quelqu'un a modifié le planning
        }
    }
}

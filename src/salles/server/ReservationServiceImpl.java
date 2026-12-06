package salles.server;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

import salles.common.Config;
import salles.common.Reservation;
import salles.common.ReservationException;
import salles.common.ReservationService;
import salles.common.Room;
import salles.common.WaitingEntry;

public class ReservationServiceImpl extends UnicastRemoteObject implements ReservationService {
    private static final long serialVersionUID = 1L;

    // ce qu'on sauvegarde sur disque
    private static class State implements Serializable {
        private static final long serialVersionUID = 1L;
        List<Reservation> reservations = new ArrayList<Reservation>();
        List<WaitingEntry> waiting = new ArrayList<WaitingEntry>();
        int nextReservationId = 1;
        int nextWaitingId = 1;
    }

    private final List<Room> rooms = new ArrayList<Room>();
    private final File dataFile;
    private final NotificationHub hub;
    private State state = new State();

    public ReservationServiceImpl(File dataFile, NotificationHub hub) throws RemoteException {
        super();
        this.dataFile = dataFile;
        this.hub = hub;

        rooms.add(new Room(1, "Amphi A1", 150, "Grand amphithéâtre, sonorisation"));
        rooms.add(new Room(2, "B12 - TP Info", 30, "30 postes, vidéoprojecteur"));
        rooms.add(new Room(3, "B14 - TD", 40, "Salle de TD, tableau blanc"));
        rooms.add(new Room(4, "C3 - Réunion", 12, "Table de réunion, écran 4K"));
        rooms.add(new Room(5, "Labo Réseaux", 20, "Switchs et routeurs Cisco"));

        load();
    }

    private void load() {
        if (!dataFile.exists()) {
            return;
        }
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(dataFile))) {
            state = (State) in.readObject();
            ServerApp.log(state.reservations.size() + " réservation(s) rechargée(s)");
        } catch (Exception e) {
            ServerApp.log("Impossible de lire " + dataFile + " (" + e.getMessage() + "), on repart de zéro");
            state = new State();
        }
    }

    private void save() {
        try {
            File parent = dataFile.getAbsoluteFile().getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            File tmp = new File(dataFile.getPath() + ".tmp");
            try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(tmp))) {
                out.writeObject(state);
            }
            Files.move(tmp.toPath(), dataFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            ServerApp.log("Sauvegarde impossible : " + e.getMessage());
        }
    }

    // ---------- outils internes ----------

    private Room findRoom(int id) {
        for (Room r : rooms) {
            if (r.getId() == id) {
                return r;
            }
        }
        return null;
    }

    private Room validate(int roomId, String date, int start, int end) throws ReservationException {
        Room room = findRoom(roomId);
        if (room == null) {
            throw new ReservationException("Cette salle n'existe pas.");
        }
        LocalDate d;
        try {
            d = LocalDate.parse(date);
        } catch (DateTimeParseException e) {
            throw new ReservationException("Date invalide : " + date);
        }
        if (d.isBefore(LocalDate.now())) {
            throw new ReservationException("Impossible de réserver dans le passé.");
        }
        if (start < Config.OPEN_HOUR || end > Config.CLOSE_HOUR || start >= end) {
            throw new ReservationException("Les salles sont ouvertes de " + Config.OPEN_HOUR + "h à " + Config.CLOSE_HOUR + "h.");
        }
        if (end - start > Config.MAX_DURATION) {
            throw new ReservationException("Durée maximale : " + Config.MAX_DURATION + " heures.");
        }
        return room;
    }

    private Reservation findConflict(int roomId, String date, int start, int end) {
        for (Reservation r : state.reservations) {
            if (r.getRoomId() == roomId && r.getDate().equals(date) && r.overlaps(start, end)) {
                return r;
            }
        }
        return null;
    }

    // un utilisateur ne peut pas être dans deux salles en même temps
    private Reservation findUserConflict(String user, String date, int start, int end) {
        for (Reservation r : state.reservations) {
            if (r.getUser().equalsIgnoreCase(user) && r.getDate().equals(date) && r.overlaps(start, end)) {
                return r;
            }
        }
        return null;
    }

    private Reservation create(String user, Room room, String date, int start, int end) {
        Reservation r = new Reservation(state.nextReservationId++, room.getId(), room.getName(), user, date, start, end);
        state.reservations.add(r);
        return r;
    }

    private String clean(String user) throws ReservationException {
        if (user == null || user.trim().isEmpty()) {
            throw new ReservationException("Nom d'utilisateur manquant.");
        }
        return user.trim();
    }

    // quand une salle se libère, on regarde si quelqu'un attendait ce créneau
    private void promoteWaiting(int roomId, String date) {
        Iterator<WaitingEntry> it = state.waiting.iterator();
        while (it.hasNext()) {
            WaitingEntry w = it.next();
            if (w.getRoomId() != roomId || !w.getDate().equals(date)) {
                continue;
            }
            boolean free = findConflict(roomId, date, w.getStartHour(), w.getEndHour()) == null;
            boolean available = findUserConflict(w.getUser(), date, w.getStartHour(), w.getEndHour()) == null;
            if (free && available) {
                Reservation r = create(w.getUser(), findRoom(roomId), date, w.getStartHour(), w.getEndHour());
                it.remove();
                ServerApp.log("Liste d'attente : " + r + " attribuée à " + w.getUser());
                hub.sendTo(w.getUser(), "PRIVATE|Une place s'est libérée ! Votre réservation est confirmée : " + r);
                hub.broadcast("INFO|" + w.getUser() + " obtient " + r + " (liste d'attente)");
            }
        }
    }

    public synchronized int countReservations() {
        return state.reservations.size();
    }

    // ---------- méthodes distantes ----------

    public synchronized List<Room> listRooms() throws RemoteException {
        return new ArrayList<Room>(rooms);
    }

    public synchronized List<Reservation> getReservations(String date) throws RemoteException {
        List<Reservation> res = new ArrayList<Reservation>();
        for (Reservation r : state.reservations) {
            if (r.getDate().equals(date)) {
                res.add(r);
            }
        }
        return res;
    }

    public synchronized List<Reservation> getUserReservations(String user) throws RemoteException {
        String today = LocalDate.now().toString();
        List<Reservation> res = new ArrayList<Reservation>();
        for (Reservation r : state.reservations) {
            if (r.getUser().equalsIgnoreCase(user) && r.getDate().compareTo(today) >= 0) {
                res.add(r);
            }
        }
        Collections.sort(res, new Comparator<Reservation>() {
            public int compare(Reservation a, Reservation b) {
                int c = a.getDate().compareTo(b.getDate());
                return c != 0 ? c : Integer.compare(a.getStartHour(), b.getStartHour());
            }
        });
        return res;
    }

    public synchronized Reservation reserve(String user, int roomId, String date, int startHour, int endHour)
            throws RemoteException, ReservationException {
        user = clean(user);
        Room room = validate(roomId, date, startHour, endHour);

        Reservation conflict = findConflict(roomId, date, startHour, endHour);
        if (conflict != null) {
            throw new ReservationException("Créneau déjà pris par " + conflict.getUser()
                    + " (" + conflict.timeRange() + "). Vous pouvez rejoindre la liste d'attente.");
        }
        Reservation mine = findUserConflict(user, date, startHour, endHour);
        if (mine != null) {
            throw new ReservationException("Vous avez déjà une réservation sur ce créneau : " + mine);
        }

        Reservation r = create(user, room, date, startHour, endHour);
        save();
        ServerApp.log(user + " réserve " + r);
        hub.broadcast("INFO|" + user + " a réservé " + r);
        return r;
    }

    public synchronized void cancel(String user, int reservationId) throws RemoteException, ReservationException {
        user = clean(user);
        Reservation target = null;
        for (Reservation r : state.reservations) {
            if (r.getId() == reservationId) {
                target = r;
                break;
            }
        }
        if (target == null) {
            throw new ReservationException("Réservation introuvable (déjà annulée ?).");
        }
        if (!target.getUser().equalsIgnoreCase(user)) {
            throw new ReservationException("Cette réservation appartient à " + target.getUser() + ".");
        }
        state.reservations.remove(target);
        ServerApp.log(user + " annule " + target);
        hub.broadcast("INFO|" + user + " a annulé " + target + " : créneau libre");
        promoteWaiting(target.getRoomId(), target.getDate());
        save();
    }

    public synchronized int joinWaitingList(String user, int roomId, String date, int startHour, int endHour)
            throws RemoteException, ReservationException {
        user = clean(user);
        Room room = validate(roomId, date, startHour, endHour);

        if (findConflict(roomId, date, startHour, endHour) == null) {
            throw new ReservationException("Ce créneau est libre, réservez-le directement.");
        }
        int position = 1;
        for (WaitingEntry w : state.waiting) {
            if (w.getRoomId() == roomId && w.getDate().equals(date)) {
                if (w.getUser().equalsIgnoreCase(user) && w.getStartHour() == startHour && w.getEndHour() == endHour) {
                    throw new ReservationException("Vous êtes déjà en liste d'attente pour ce créneau.");
                }
                position++;
            }
        }
        WaitingEntry w = new WaitingEntry(state.nextWaitingId++, user, roomId, room.getName(), date, startHour, endHour);
        state.waiting.add(w);
        save();
        ServerApp.log(user + " en attente pour " + w + " (position " + position + ")");
        return position;
    }

    public synchronized List<WaitingEntry> getUserWaiting(String user) throws RemoteException {
        List<WaitingEntry> res = new ArrayList<WaitingEntry>();
        for (WaitingEntry w : state.waiting) {
            if (w.getUser().equalsIgnoreCase(user)) {
                res.add(w);
            }
        }
        return res;
    }

    public synchronized void leaveWaitingList(String user, int waitingId) throws RemoteException, ReservationException {
        Iterator<WaitingEntry> it = state.waiting.iterator();
        while (it.hasNext()) {
            WaitingEntry w = it.next();
            if (w.getId() == waitingId && w.getUser().equalsIgnoreCase(user)) {
                it.remove();
                save();
                return;
            }
        }
        throw new ReservationException("Entrée introuvable dans la liste d'attente.");
    }
}

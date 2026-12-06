package salles.common;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

/**
 * Interface distante exposée par le serveur via le registre RMI.
 */
public interface ReservationService extends Remote {

    List<Room> listRooms() throws RemoteException;

    // toutes les réservations d'une journée
    List<Reservation> getReservations(String date) throws RemoteException;

    List<Reservation> getUserReservations(String user) throws RemoteException;

    Reservation reserve(String user, int roomId, String date, int startHour, int endHour)
            throws RemoteException, ReservationException;

    void cancel(String user, int reservationId) throws RemoteException, ReservationException;

    // renvoie la position dans la file d'attente
    int joinWaitingList(String user, int roomId, String date, int startHour, int endHour)
            throws RemoteException, ReservationException;

    List<WaitingEntry> getUserWaiting(String user) throws RemoteException;

    void leaveWaitingList(String user, int waitingId) throws RemoteException, ReservationException;
}

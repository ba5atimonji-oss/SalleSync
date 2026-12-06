package salles.common;

import java.io.Serializable;

public class Reservation implements Serializable {
    private static final long serialVersionUID = 1L;

    private final int id;
    private final int roomId;
    private final String roomName;
    private final String user;
    private final String date; // yyyy-MM-dd
    private final int startHour;
    private final int endHour;

    public Reservation(int id, int roomId, String roomName, String user, String date, int startHour, int endHour) {
        this.id = id;
        this.roomId = roomId;
        this.roomName = roomName;
        this.user = user;
        this.date = date;
        this.startHour = startHour;
        this.endHour = endHour;
    }

    public int getId() { return id; }
    public int getRoomId() { return roomId; }
    public String getRoomName() { return roomName; }
    public String getUser() { return user; }
    public String getDate() { return date; }
    public int getStartHour() { return startHour; }
    public int getEndHour() { return endHour; }

    public boolean overlaps(int start, int end) {
        return start < endHour && startHour < end;
    }

    public String timeRange() {
        return startHour + "h-" + endHour + "h";
    }

    @Override
    public String toString() {
        return roomName + " le " + date + " de " + timeRange();
    }
}

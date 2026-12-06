package salles.common;

import java.io.Serializable;

public class WaitingEntry implements Serializable {
    private static final long serialVersionUID = 1L;

    private final int id;
    private final String user;
    private final int roomId;
    private final String roomName;
    private final String date;
    private final int startHour;
    private final int endHour;

    public WaitingEntry(int id, String user, int roomId, String roomName, String date, int startHour, int endHour) {
        this.id = id;
        this.user = user;
        this.roomId = roomId;
        this.roomName = roomName;
        this.date = date;
        this.startHour = startHour;
        this.endHour = endHour;
    }

    public int getId() { return id; }
    public String getUser() { return user; }
    public int getRoomId() { return roomId; }
    public String getRoomName() { return roomName; }
    public String getDate() { return date; }
    public int getStartHour() { return startHour; }
    public int getEndHour() { return endHour; }

    @Override
    public String toString() {
        return roomName + " le " + date + " de " + startHour + "h-" + endHour + "h";
    }
}

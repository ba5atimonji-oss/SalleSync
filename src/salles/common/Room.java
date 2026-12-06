package salles.common;

import java.io.Serializable;

public class Room implements Serializable {
    private static final long serialVersionUID = 1L;

    private final int id;
    private final String name;
    private final int capacity;
    private final String description;

    public Room(int id, String name, int capacity, String description) {
        this.id = id;
        this.name = name;
        this.capacity = capacity;
        this.description = description;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public int getCapacity() { return capacity; }
    public String getDescription() { return description; }

    @Override
    public String toString() {
        return name + " (" + capacity + " places)";
    }
}

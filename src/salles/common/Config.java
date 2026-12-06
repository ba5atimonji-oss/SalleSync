package salles.common;

public final class Config {
    public static final String SERVICE_NAME = "ReservationService";
    public static final int RMI_PORT = 1099;
    public static final int TCP_PORT = 9100;
    public static final int UDP_PORT = 9200;

    // horaires d'ouverture des salles
    public static final int OPEN_HOUR = 8;
    public static final int CLOSE_HOUR = 19;
    public static final int MAX_DURATION = 4;

    private Config() {
    }
}

import java.util.Objects;

public class Ride {

    private final int rideId;
    private final String source;
    private final String destination;
    private final int totalSeats;
    private int availableSeats;
    private double fare;
    private final int ownerId;

    public Ride(int rideId, String source, String destination,
                int totalSeats, double fare, User owner) {

        if (totalSeats <= 0 || fare <= 0)
            throw new IllegalArgumentException("Invalid ride data");

        this.rideId = rideId;
        this.source = source;
        this.destination = destination;
        this.totalSeats = totalSeats;
        this.availableSeats = totalSeats;
        this.fare = fare;
        this.ownerId = owner.getUserId();
    }

    public int getRideId() {
        return rideId;
    }

    public int getAvailableSeats() {
        return availableSeats;
    }

    public double getFare() {
        return fare;
    }

    public boolean canBook(int seats) {
        return seats > 0 && availableSeats >= seats;
    }

    public void bookSeats(int seats) {
        if (!canBook(seats))
            throw new IllegalStateException("Not enough seats");
        availableSeats -= seats;
    }

    public void releaseSeats(int seats) {
        availableSeats += seats;
    }

    public boolean matches(String src, String dest) {
        return source.equalsIgnoreCase(src)
                && destination.equalsIgnoreCase(dest);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Ride && ((Ride) o).rideId == rideId;
    }

    @Override
    public int hashCode() {
        return Objects.hash(rideId);
    }

    @Override
    public String toString() {
        return "Ride{id=" + rideId +
                ", " + source + " → " + destination +
                ", seats=" + availableSeats +
                ", fare=" + fare + "}";
    }
}
import java.util.Objects;

public class Booking {

    private final int bookingId;
    private final int rideId;
    private final int userId;
    private int seatsBooked;
    private double totalFare;

    public Booking(int bookingId, Ride ride, User user, int seats) {

        this.bookingId = bookingId;
        this.rideId = ride.getRideId();
        this.userId = user.getUserId();
        this.seatsBooked = seats;
        this.totalFare = seats * ride.getFare();
    }

    public int getBookingId() {
        return bookingId;
    }

    public int getSeatsBooked() {
        return seatsBooked;
    }

    public void updateSeats(Ride ride, int newSeats) {
        int diff = newSeats - seatsBooked;

        if (diff > 0)
            ride.bookSeats(diff);
        else
            ride.releaseSeats(-diff);

        seatsBooked = newSeats;
        totalFare = newSeats * ride.getFare();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Booking && ((Booking) o).bookingId == bookingId;
    }

    @Override
    public int hashCode() {
        return Objects.hash(bookingId);
    }

    @Override
    public String toString() {
        return "Booking{id=" + bookingId +
                ", rideId=" + rideId +
                ", seats=" + seatsBooked +
                ", totalFare=" + totalFare + "}";
    }
}
import java.util.*;

public class RideBookingSystem {

    private final List<User> users = new ArrayList<>();
    private final List<Ride> rides = new ArrayList<>();
    private final List<Booking> bookings = new ArrayList<>();

    private int userIdCounter = 1;
    private int rideIdCounter = 1;
    private int bookingIdCounter = 1;

    // ---------- USER ----------

    public User signup(String name, String email, String password) {
        User user = new User(userIdCounter++, name, email, password);
        users.add(user);
        return user;
    }

    public User login(String email, String password) {
        for (User u : users) {
            if (u.getEmail().equals(email) && u.checkPassword(password))
                return u;
        }
        return null;
    }

    // ---------- RIDE ----------

    public void createRide(String src, String dest, int seats, double fare, User user) {
        Ride ride = new Ride(rideIdCounter++, src, dest, seats, fare, user);
        rides.add(ride);
    }

    public List<Ride> showAllRides() {
        return new ArrayList<>(rides);
    }

    public List<Ride> searchRide(String src, String dest, int seats) {
        List<Ride> result = new ArrayList<>();
        for (Ride r : rides) {
            if (r.matches(src, dest) && r.getAvailableSeats() >= seats)
                result.add(r);
        }
        return result;
    }

    private Ride getRideById(int id) {
        for (Ride r : rides)
            if (r.getRideId() == id) return r;
        return null;
    }

    // ---------- BOOKING ----------

    public Booking bookRide(int rideId, User user, int seats) {

        Ride ride = getRideById(rideId);
        if (ride == null || !ride.canBook(seats))
            return null;

        ride.bookSeats(seats);

        Booking booking = new Booking(
                bookingIdCounter++, ride, user, seats
        );

        bookings.add(booking);
        return booking;
    }

    public void cancelBooking(int bookingId) {
        Iterator<Booking> it = bookings.iterator();

        while (it.hasNext()) {
            Booking b = it.next();
            if (b.getBookingId() == bookingId) {
                Ride ride = getRideById(b.getBookingId());
                it.remove();
                break;
            }
        }
    }
}
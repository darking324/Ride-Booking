import java.util.ArrayList;
import java.util.List;

public class RideBookingSystem {

    // ================= DATA STORAGE =================

    private List<User> userList = new ArrayList<>();
    private List<Ride> rideList = new ArrayList<>();
    private List<Booking> bookingList = new ArrayList<>();

    private int bookingIdCounter = 1;

    // ================= USER SECTION =================

    // signup
    public User signup(int id, String name, String email, String password) {
        User user = new User(id, name, email, password);
        userList.add(user);
        return user;
    }

    // login
    public User login(String email, String password) {

        for (User user : userList) {

            if (user.email.equals(email) && user.password.equals(password)) {
                System.out.println("Login successful");
                return user;
            }
        }

        System.out.println("Wrong credentials");
        return null;
    }

    public void updateUserDetails(User user, String newName, String newPassword) {
        user.name = newName;
        user.password = newPassword;
    }

    public void deleteUserDetails(User user) {
        userList.remove(user);
    }

    // ================= RIDE SECTION =================

    public void createRide(int id, String source, String destination,
                           int seats, double fare, User user) {

        Ride ride = new Ride(id, source, destination, seats, fare, user);
        rideList.add(ride);
    }

    public List<Ride> showAllRide() {
        return rideList;
    }

    public Ride getRideById(int rideId) {
        for (Ride ride : rideList) {
            if (ride.id == rideId) {
                return ride;
            }
        }
        return null;
    }

    public List<Ride> searchRide(String source, String destination, int seats) {

        List<Ride> availableRide = new ArrayList<>();

        for (Ride ride : rideList) {
            if (ride.source.equalsIgnoreCase(source)
                    && ride.destination.equalsIgnoreCase(destination)
                    && ride.available_seats >= seats) {

                availableRide.add(ride);
            }
        }
        return availableRide;
    }

    public void updateRideFare(int rideId, double newFare) {
        Ride ride = getRideById(rideId);
        if (ride != null) {
            ride.fare = newFare;
        }
    }

    public void deleteRide(int rideId) {
        Ride ride = getRideById(rideId);
        if (ride != null) {
            rideList.remove(ride);
        }
    }

    // ================= BOOKING SECTION =================

    public Booking bookRide(int rideId, User user, int seatsBooked) {

        Ride ride = getRideById(rideId);

        if (ride == null) {
            System.out.println("Ride not found");
            return null;
        }

        if (ride.available_seats < seatsBooked) {
            System.out.println("Not enough seats available");
            return null;
        }

        double totalFare = ride.fare * seatsBooked;

        Booking booking = new Booking(
                bookingIdCounter++,
                ride,
                user,
                seatsBooked,
                totalFare
        );

        bookingList.add(booking);

        // update seats
        ride.available_seats -= seatsBooked;

        return booking;
    }

    public List<Booking> viewRideBooked(User user) {

        List<Booking> result = new ArrayList<>();

        for (Booking booking : bookingList) {
            if (booking.user.equals(user)) {
                result.add(booking);
            }
        }
        return result;
    }

    public List<Ride> viewRideCreated(User user) {

        List<Ride> result = new ArrayList<>();

        for (Ride ride : rideList) {
            if (ride.user.equals(user)) {
                result.add(ride);
            }
        }
        return result;
    }

    public void updateBookingSeats(int bookingId, int newSeats) {

        for (Booking booking : bookingList) {

            if (booking.booking_id == bookingId) {

                Ride ride = booking.ride;

                int diff = newSeats - booking.seats_booked;

                if (ride.available_seats >= diff) {
                    ride.available_seats -= diff;
                    booking.seats_booked = newSeats;
                    booking.total_fare = newSeats * ride.fare;
                }
                return;
            }
        }
    }

    public void deleteBooking(int bookingId) {

        for (Booking booking : bookingList) {
            if (booking.booking_id == bookingId) {
                booking.ride.available_seats += booking.seats_booked;
                bookingList.remove(booking);
                return;
            }
        }
    }
}
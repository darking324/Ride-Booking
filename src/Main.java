import java.util.ArrayList;
import java.util.List;

public class Main {

    public static void main(String[] args) {

        RideBookingSystem system = new RideBookingSystem();

        User user1 = system.signup("Abhishek", "abhi@gmail.com", "1234");
        User user2 = system.signup("Rahul", "rahul@gmail.com", "1111");

        system.createRide("Jaipur", "Delhi", 5, 725, user1);
        system.createRide("Greater Noida", "Agra", 3, 340, user1);
        system.createRide("Gurugram", "Faridabad", 2, 180, user2);

        System.out.println(system.showAllRides());

        Booking booking = system.bookRide(1, user2, 2);
        System.out.println(booking);
    }
}
import java.util.ArrayList;
import java.util.List;

public class Main {

    public static void main(String[] args) {

        RideBookingSystem rideBookingSystem = new RideBookingSystem();

        User user1 = new User(1, "Abhishek", "abhi@gmail.com", "1234");
        User user2 = new User(2, "Rahul", "rahul@gmail.com", "1111");

        rideBookingSystem.createRide(1, "Jaipur", "Delhi", 5, 725.00, user1);
        rideBookingSystem.createRide(2, "Greater Noida", "Agra", 3, 340.00, user1);
        rideBookingSystem.createRide(3, "Gurugram", "Faridabad", 2, 180.00, user2);
        rideBookingSystem.createRide(4, "Gurugram", "Delhi", 2, 80.00, user2);
        rideBookingSystem.createRide(5, "Gurugram", "Varanasi", 2, 340.00, user1);

        System.out.println(rideBookingSystem.showAllRide());
    }
}

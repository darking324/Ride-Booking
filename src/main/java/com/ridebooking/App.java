package com.ridebooking;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.mindrot.jbcrypt.BCrypt;
import spark.Request;
import spark.Response;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import static spark.Spark.after;
import static spark.Spark.before;
import static spark.Spark.delete;
import static spark.Spark.exception;
import static spark.Spark.get;
import static spark.Spark.halt;
import static spark.Spark.notFound;
import static spark.Spark.path;
import static spark.Spark.port;
import static spark.Spark.post;
import static spark.Spark.staticFiles;

public class App {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[\\w._%+-]+@[\\w.-]+\\.[A-Za-z]{2,}$");

    public static void main(String[] args) {
        Database.init();

        int appPort = parsePort(System.getenv("PORT"));
        port(appPort);

        staticFiles.location("/public");

        before("/api/*", (request, response) -> response.type("application/json"));
        after("/api/*", (request, response) -> response.header("Cache-Control", "no-store"));

        exception(Exception.class, (exception, request, response) -> {
            if (!request.pathInfo().startsWith("/api")) {
                return;
            }
            response.status(500);
            response.type("application/json");
            response.body(message("Internal server error. Please try again."));
            exception.printStackTrace();
        });

        notFound((request, response) -> {
            if (request.pathInfo().startsWith("/api")) {
                response.type("application/json");
                response.status(404);
                return message("API endpoint not found.");
            }
            return "Not Found";
        });

        path("/api", () -> {
            post("/auth/signup", (request, response) -> {
                JsonObject body = parseBody(request.body());
                String name = requiredString(body, "name");
                String email = requiredString(body, "email").toLowerCase(Locale.ROOT);
                String password = requiredString(body, "password");

                if (!EMAIL_PATTERN.matcher(email).matches()) {
                    halt(400, message("Please enter a valid email address."));
                }
                if (password.length() < 6) {
                    halt(400, message("Password must be at least 6 characters long."));
                }

                if (Database.getUserByEmail(email) != null) {
                    response.status(409);
                    return message("An account with this email already exists.");
                }

                String passwordHash = BCrypt.hashpw(password, BCrypt.gensalt(12));
                Database.UserRecord created = Database.createUser(name, email, passwordHash);
                String token = Database.createSession(created.id());

                response.status(201);
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("message", "Account created successfully.");
                payload.put("token", token);
                payload.put("user", created.toPublicMap());
                return GSON.toJson(payload);
            });

            post("/auth/login", (request, response) -> {
                JsonObject body = parseBody(request.body());
                String email = requiredString(body, "email").toLowerCase(Locale.ROOT);
                String password = requiredString(body, "password");

                Database.UserRecord user = Database.getUserByEmail(email);
                if (user == null || !BCrypt.checkpw(password, user.passwordHash())) {
                    response.status(401);
                    return message("Invalid email or password.");
                }

                String token = Database.createSession(user.id());
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("message", "Login successful.");
                payload.put("token", token);
                payload.put("user", user.toPublicMap());
                return GSON.toJson(payload);
            });

            get("/auth/me", (request, response) -> {
                int userId = requireAuth(request);
                Database.UserRecord user = Database.getUserById(userId);
                if (user == null) {
                    response.status(404);
                    return message("User not found.");
                }
                return GSON.toJson(user.toPublicMap());
            });

            post("/auth/logout", (request, response) -> {
                String token = extractToken(request);
                if (token == null) {
                    response.status(400);
                    return message("Missing authorization token.");
                }
                Database.deleteSession(token);
                return message("Logged out successfully.");
            });

            get("/rides", (request, response) -> {
                String source = optionalQuery(request, "source");
                String destination = optionalQuery(request, "destination");
                Integer seats = optionalInt(request.queryParams("seats"), "seats");

                List<Map<String, Object>> rides = Database.searchRides(source, destination, seats);
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("count", rides.size());
                payload.put("rides", rides);
                return GSON.toJson(payload);
            });

            post("/rides", (request, response) -> {
                int ownerId = requireAuth(request);
                JsonObject body = parseBody(request.body());

                String source = requiredString(body, "source");
                String destination = requiredString(body, "destination");
                int totalSeats = requiredInt(body, "totalSeats", 1);
                double fare = requiredDouble(body, "fare", 1.0);
                String departureTime = optionalString(body, "departureTime");

                int rideId = Database.createRide(ownerId, source, destination, totalSeats, fare, departureTime);
                Map<String, Object> ride = Database.getRideById(rideId);

                response.status(201);
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("message", "Ride published successfully.");
                payload.put("ride", ride);
                return GSON.toJson(payload);
            });

            post("/rides/:id/book", (request, response) -> {
                int userId = requireAuth(request);
                int rideId = requiredPathInt(request.params(":id"), "ride id");
                JsonObject body = parseBody(request.body());
                int seats = requiredInt(body, "seats", 1);

                ActionResult result = Database.bookRide(rideId, userId, seats);
                response.status(result.httpCode());
                return GSON.toJson(result.payload());
            });

            get("/bookings/me", (request, response) -> {
                int userId = requireAuth(request);
                List<Map<String, Object>> bookings = Database.getBookingsForUser(userId);
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("count", bookings.size());
                payload.put("bookings", bookings);
                return GSON.toJson(payload);
            });

            delete("/bookings/:id", (request, response) -> {
                int userId = requireAuth(request);
                int bookingId = requiredPathInt(request.params(":id"), "booking id");

                ActionResult result = Database.cancelBooking(bookingId, userId);
                response.status(result.httpCode());
                return GSON.toJson(result.payload());
            });

            get("/stats", (request, response) -> GSON.toJson(Database.getStats()));
        });
    }

    private static int parsePort(String rawPort) {
        if (rawPort == null || rawPort.isBlank()) {
            return 4567;
        }
        try {
            return Integer.parseInt(rawPort.trim());
        } catch (NumberFormatException ex) {
            return 4567;
        }
    }

    private static JsonObject parseBody(String body) {
        try {
            JsonElement parsed = JsonParser.parseString(body);
            if (!parsed.isJsonObject()) {
                halt(400, message("Request body must be a JSON object."));
            }
            return parsed.getAsJsonObject();
        } catch (Exception ex) {
            halt(400, message("Invalid JSON request body."));
            return new JsonObject();
        }
    }

    private static String requiredString(JsonObject body, String fieldName) {
        if (!body.has(fieldName) || body.get(fieldName).isJsonNull()) {
            halt(400, message("Missing required field: " + fieldName));
        }
        String value = body.get(fieldName).getAsString().trim();
        if (value.isEmpty()) {
            halt(400, message("Field cannot be empty: " + fieldName));
        }
        return value;
    }

    private static String optionalString(JsonObject body, String fieldName) {
        if (!body.has(fieldName) || body.get(fieldName).isJsonNull()) {
            return null;
        }
        String value = body.get(fieldName).getAsString().trim();
        return value.isEmpty() ? null : value;
    }

    private static int requiredInt(JsonObject body, String fieldName, int minValue) {
        if (!body.has(fieldName) || body.get(fieldName).isJsonNull()) {
            halt(400, message("Missing required field: " + fieldName));
        }
        try {
            int value = body.get(fieldName).getAsInt();
            if (value < minValue) {
                halt(400, message(fieldName + " must be at least " + minValue + "."));
            }
            return value;
        } catch (Exception ex) {
            halt(400, message("Invalid number for field: " + fieldName));
            return minValue;
        }
    }

    private static double requiredDouble(JsonObject body, String fieldName, double minValue) {
        if (!body.has(fieldName) || body.get(fieldName).isJsonNull()) {
            halt(400, message("Missing required field: " + fieldName));
        }
        try {
            double value = body.get(fieldName).getAsDouble();
            if (value < minValue) {
                halt(400, message(fieldName + " must be at least " + minValue + "."));
            }
            return value;
        } catch (Exception ex) {
            halt(400, message("Invalid number for field: " + fieldName));
            return minValue;
        }
    }

    private static Integer optionalInt(String rawValue, String fieldName) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        try {
            int value = Integer.parseInt(rawValue.trim());
            if (value < 1) {
                halt(400, message(fieldName + " must be greater than zero."));
            }
            return value;
        } catch (NumberFormatException ex) {
            halt(400, message("Invalid query number for: " + fieldName));
            return null;
        }
    }

    private static String optionalQuery(Request request, String queryName) {
        String value = request.queryParams(queryName);
        if (value == null) {
            return null;
        }
        String cleaned = value.trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    private static int requiredPathInt(String rawPathValue, String fieldName) {
        try {
            return Integer.parseInt(rawPathValue);
        } catch (NumberFormatException ex) {
            halt(400, message("Invalid " + fieldName + "."));
            return -1;
        }
    }

    private static String message(String text) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("message", text);
        return GSON.toJson(payload);
    }

    private static String extractToken(Request request) {
        String authHeader = request.headers("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        String token = authHeader.substring(7).trim();
        return token.isEmpty() ? null : token;
    }

    private static int requireAuth(Request request) {
        String token = extractToken(request);
        if (token == null) {
            halt(401, message("Unauthorized. Please log in first."));
        }

        Integer userId = Database.getUserIdFromSession(token);
        if (userId == null) {
            halt(401, message("Session expired or invalid. Please log in again."));
        }
        return userId;
    }

    static class Database {

        private static final String JDBC_URL = "jdbc:sqlite:ride_booking.db";
        private static final long SESSION_TTL_MS = 1000L * 60 * 60 * 24 * 7;

        static void init() {
            try (Connection connection = connect(); Statement statement = connection.createStatement()) {
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS users (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name TEXT NOT NULL,
                        email TEXT NOT NULL UNIQUE,
                        password_hash TEXT NOT NULL,
                        created_at TEXT DEFAULT CURRENT_TIMESTAMP
                    )
                    """);

                statement.execute("""
                    CREATE TABLE IF NOT EXISTS rides (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        source TEXT NOT NULL,
                        destination TEXT NOT NULL,
                        total_seats INTEGER NOT NULL,
                        available_seats INTEGER NOT NULL,
                        fare REAL NOT NULL,
                        departure_time TEXT,
                        owner_id INTEGER NOT NULL,
                        created_at TEXT DEFAULT CURRENT_TIMESTAMP,
                        FOREIGN KEY(owner_id) REFERENCES users(id)
                    )
                    """);

                statement.execute("""
                    CREATE TABLE IF NOT EXISTS bookings (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        ride_id INTEGER NOT NULL,
                        user_id INTEGER NOT NULL,
                        seats_booked INTEGER NOT NULL,
                        total_fare REAL NOT NULL,
                        status TEXT NOT NULL DEFAULT 'CONFIRMED',
                        created_at TEXT DEFAULT CURRENT_TIMESTAMP,
                        FOREIGN KEY(ride_id) REFERENCES rides(id),
                        FOREIGN KEY(user_id) REFERENCES users(id)
                    )
                    """);

                statement.execute("""
                    CREATE TABLE IF NOT EXISTS sessions (
                        token TEXT PRIMARY KEY,
                        user_id INTEGER NOT NULL,
                        expires_at INTEGER NOT NULL,
                        created_at TEXT DEFAULT CURRENT_TIMESTAMP,
                        FOREIGN KEY(user_id) REFERENCES users(id)
                    )
                    """);
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to initialize database", ex);
            }

            seedDemoData();
        }

        private static Connection connect() throws SQLException {
            Connection connection = DriverManager.getConnection(JDBC_URL);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
            }
            return connection;
        }

        static UserRecord createUser(String name, String email, String passwordHash) {
            String sql = "INSERT INTO users(name, email, password_hash) VALUES (?, ?, ?)";
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, name);
                statement.setString(2, email.toLowerCase(Locale.ROOT));
                statement.setString(3, passwordHash);
                statement.executeUpdate();

                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (keys.next()) {
                        int userId = keys.getInt(1);
                        return new UserRecord(userId, name, email.toLowerCase(Locale.ROOT), passwordHash);
                    }
                }
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to create user", ex);
            }
            throw new RuntimeException("Unable to create user");
        }

        static UserRecord getUserByEmail(String email) {
            String sql = "SELECT id, name, email, password_hash FROM users WHERE lower(email) = lower(?)";
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, email);

                try (ResultSet resultSet = statement.executeQuery()) {
                    if (resultSet.next()) {
                        return new UserRecord(
                            resultSet.getInt("id"),
                            resultSet.getString("name"),
                            resultSet.getString("email"),
                            resultSet.getString("password_hash")
                        );
                    }
                }
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to fetch user", ex);
            }
            return null;
        }

        static UserRecord getUserById(int userId) {
            String sql = "SELECT id, name, email, password_hash FROM users WHERE id = ?";
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, userId);

                try (ResultSet resultSet = statement.executeQuery()) {
                    if (resultSet.next()) {
                        return new UserRecord(
                            resultSet.getInt("id"),
                            resultSet.getString("name"),
                            resultSet.getString("email"),
                            resultSet.getString("password_hash")
                        );
                    }
                }
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to fetch user", ex);
            }
            return null;
        }

        static String createSession(int userId) {
            String token = UUID.randomUUID().toString();
            long expiresAt = System.currentTimeMillis() + SESSION_TTL_MS;
            String sql = "INSERT INTO sessions(token, user_id, expires_at) VALUES (?, ?, ?)";

            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, token);
                statement.setInt(2, userId);
                statement.setLong(3, expiresAt);
                statement.executeUpdate();
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to create user session", ex);
            }
            return token;
        }

        static Integer getUserIdFromSession(String token) {
            String sql = "SELECT user_id, expires_at FROM sessions WHERE token = ?";
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, token);

                try (ResultSet resultSet = statement.executeQuery()) {
                    if (!resultSet.next()) {
                        return null;
                    }

                    long expiresAt = resultSet.getLong("expires_at");
                    if (expiresAt < System.currentTimeMillis()) {
                        deleteSession(token);
                        return null;
                    }

                    return resultSet.getInt("user_id");
                }
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to validate session", ex);
            }
        }

        static void deleteSession(String token) {
            String sql = "DELETE FROM sessions WHERE token = ?";
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, token);
                statement.executeUpdate();
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to clear session", ex);
            }
        }

        static List<Map<String, Object>> searchRides(String source, String destination, Integer seats) {
            StringBuilder sql = new StringBuilder("""
                SELECT r.id,
                       r.source,
                       r.destination,
                       r.total_seats,
                       r.available_seats,
                       r.fare,
                       r.departure_time,
                       r.owner_id,
                       r.created_at,
                       u.name AS owner_name
                FROM rides r
                INNER JOIN users u ON r.owner_id = u.id
                WHERE 1 = 1
                """);

            List<Object> values = new ArrayList<>();
            if (source != null) {
                sql.append(" AND lower(r.source) LIKE lower(?)");
                values.add("%" + source + "%");
            }
            if (destination != null) {
                sql.append(" AND lower(r.destination) LIKE lower(?)");
                values.add("%" + destination + "%");
            }
            if (seats != null) {
                sql.append(" AND r.available_seats >= ?");
                values.add(seats);
            }

            sql.append(" ORDER BY CASE WHEN r.departure_time IS NULL THEN 1 ELSE 0 END, r.departure_time ASC, r.created_at DESC");

            List<Map<String, Object>> rides = new ArrayList<>();
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql.toString())) {

                for (int i = 0; i < values.size(); i++) {
                    statement.setObject(i + 1, values.get(i));
                }

                try (ResultSet resultSet = statement.executeQuery()) {
                    while (resultSet.next()) {
                        rides.add(rideFromResultSet(resultSet));
                    }
                }
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to search rides", ex);
            }
            return rides;
        }

        static int createRide(int ownerId, String source, String destination, int totalSeats, double fare, String departureTime) {
            String sql = """
                INSERT INTO rides(source, destination, total_seats, available_seats, fare, departure_time, owner_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;

            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

                statement.setString(1, source);
                statement.setString(2, destination);
                statement.setInt(3, totalSeats);
                statement.setInt(4, totalSeats);
                statement.setDouble(5, fare);
                statement.setString(6, departureTime);
                statement.setInt(7, ownerId);
                statement.executeUpdate();

                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (keys.next()) {
                        return keys.getInt(1);
                    }
                }
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to create ride", ex);
            }
            throw new RuntimeException("Unable to create ride");
        }

        static Map<String, Object> getRideById(int rideId) {
            String sql = """
                SELECT r.id,
                       r.source,
                       r.destination,
                       r.total_seats,
                       r.available_seats,
                       r.fare,
                       r.departure_time,
                       r.owner_id,
                       r.created_at,
                       u.name AS owner_name
                FROM rides r
                INNER JOIN users u ON r.owner_id = u.id
                WHERE r.id = ?
                """;

            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, rideId);

                try (ResultSet resultSet = statement.executeQuery()) {
                    if (resultSet.next()) {
                        return rideFromResultSet(resultSet);
                    }
                }
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to fetch ride", ex);
            }
            return null;
        }

        static ActionResult bookRide(int rideId, int userId, int seats) {
            if (seats <= 0) {
                return ActionResult.error(400, "Seats must be at least 1.");
            }

            String rideQuery = "SELECT id, owner_id, available_seats, fare FROM rides WHERE id = ?";
            String updateRide = "UPDATE rides SET available_seats = available_seats - ? WHERE id = ? AND available_seats >= ?";
            String insertBooking = """
                INSERT INTO bookings(ride_id, user_id, seats_booked, total_fare, status)
                VALUES (?, ?, ?, ?, 'CONFIRMED')
                """;

            try (Connection connection = connect()) {
                connection.setAutoCommit(false);
                try {
                    int ownerId;
                    int availableSeats;
                    double fare;

                    try (PreparedStatement rideStatement = connection.prepareStatement(rideQuery)) {
                        rideStatement.setInt(1, rideId);
                        try (ResultSet resultSet = rideStatement.executeQuery()) {
                            if (!resultSet.next()) {
                                connection.rollback();
                                return ActionResult.error(404, "Ride not found.");
                            }
                            ownerId = resultSet.getInt("owner_id");
                            availableSeats = resultSet.getInt("available_seats");
                            fare = resultSet.getDouble("fare");
                        }
                    }

                    if (ownerId == userId) {
                        connection.rollback();
                        return ActionResult.error(400, "You cannot book your own ride.");
                    }

                    if (availableSeats < seats) {
                        connection.rollback();
                        return ActionResult.error(409, "Not enough seats available.");
                    }

                    try (PreparedStatement updateStatement = connection.prepareStatement(updateRide)) {
                        updateStatement.setInt(1, seats);
                        updateStatement.setInt(2, rideId);
                        updateStatement.setInt(3, seats);
                        int affected = updateStatement.executeUpdate();
                        if (affected == 0) {
                            connection.rollback();
                            return ActionResult.error(409, "Seat availability changed. Please try again.");
                        }
                    }

                    int bookingId;
                    try (PreparedStatement bookingStatement = connection.prepareStatement(insertBooking, Statement.RETURN_GENERATED_KEYS)) {
                        bookingStatement.setInt(1, rideId);
                        bookingStatement.setInt(2, userId);
                        bookingStatement.setInt(3, seats);
                        bookingStatement.setDouble(4, fare * seats);
                        bookingStatement.executeUpdate();

                        try (ResultSet keys = bookingStatement.getGeneratedKeys()) {
                            if (!keys.next()) {
                                connection.rollback();
                                return ActionResult.error(500, "Unable to create booking.");
                            }
                            bookingId = keys.getInt(1);
                        }
                    }

                    connection.commit();

                    Map<String, Object> booking = new LinkedHashMap<>();
                    booking.put("bookingId", bookingId);
                    booking.put("rideId", rideId);
                    booking.put("seatsBooked", seats);
                    booking.put("totalFare", fare * seats);
                    booking.put("status", "CONFIRMED");

                    Map<String, Object> payload = new LinkedHashMap<>();
                    payload.put("message", "Ride booked successfully.");
                    payload.put("booking", booking);
                    return new ActionResult(201, payload);
                } catch (SQLException ex) {
                    connection.rollback();
                    throw ex;
                } finally {
                    connection.setAutoCommit(true);
                }
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to book ride", ex);
            }
        }

        static List<Map<String, Object>> getBookingsForUser(int userId) {
            String sql = """
                SELECT b.id,
                       b.ride_id,
                       b.user_id,
                       b.seats_booked,
                       b.total_fare,
                       b.status,
                       b.created_at,
                       r.source,
                       r.destination,
                       r.departure_time,
                       r.fare
                FROM bookings b
                INNER JOIN rides r ON b.ride_id = r.id
                WHERE b.user_id = ?
                ORDER BY b.created_at DESC
                """;

            List<Map<String, Object>> bookings = new ArrayList<>();
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, userId);

                try (ResultSet resultSet = statement.executeQuery()) {
                    while (resultSet.next()) {
                        Map<String, Object> booking = new LinkedHashMap<>();
                        booking.put("id", resultSet.getInt("id"));
                        booking.put("rideId", resultSet.getInt("ride_id"));
                        booking.put("userId", resultSet.getInt("user_id"));
                        booking.put("seatsBooked", resultSet.getInt("seats_booked"));
                        booking.put("totalFare", resultSet.getDouble("total_fare"));
                        booking.put("status", resultSet.getString("status"));
                        booking.put("createdAt", resultSet.getString("created_at"));
                        booking.put("source", resultSet.getString("source"));
                        booking.put("destination", resultSet.getString("destination"));
                        booking.put("departureTime", resultSet.getString("departure_time"));
                        booking.put("fare", resultSet.getDouble("fare"));
                        bookings.add(booking);
                    }
                }
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to fetch bookings", ex);
            }
            return bookings;
        }

        static ActionResult cancelBooking(int bookingId, int userId) {
            String queryBooking = "SELECT ride_id, seats_booked, status FROM bookings WHERE id = ? AND user_id = ?";
            String cancelSql = "UPDATE bookings SET status = 'CANCELLED' WHERE id = ?";
            String restoreSeatSql = """
                UPDATE rides
                SET available_seats = MIN(total_seats, available_seats + ?)
                WHERE id = ?
                """;

            try (Connection connection = connect()) {
                connection.setAutoCommit(false);
                try {
                    int rideId;
                    int seatsBooked;
                    String status;

                    try (PreparedStatement bookingStatement = connection.prepareStatement(queryBooking)) {
                        bookingStatement.setInt(1, bookingId);
                        bookingStatement.setInt(2, userId);
                        try (ResultSet resultSet = bookingStatement.executeQuery()) {
                            if (!resultSet.next()) {
                                connection.rollback();
                                return ActionResult.error(404, "Booking not found.");
                            }
                            rideId = resultSet.getInt("ride_id");
                            seatsBooked = resultSet.getInt("seats_booked");
                            status = resultSet.getString("status");
                        }
                    }

                    if (!"CONFIRMED".equalsIgnoreCase(status)) {
                        connection.rollback();
                        return ActionResult.error(409, "Only confirmed bookings can be cancelled.");
                    }

                    try (PreparedStatement cancelStatement = connection.prepareStatement(cancelSql)) {
                        cancelStatement.setInt(1, bookingId);
                        cancelStatement.executeUpdate();
                    }

                    try (PreparedStatement restoreStatement = connection.prepareStatement(restoreSeatSql)) {
                        restoreStatement.setInt(1, seatsBooked);
                        restoreStatement.setInt(2, rideId);
                        restoreStatement.executeUpdate();
                    }

                    connection.commit();
                    return ActionResult.success("Booking cancelled successfully.");
                } catch (SQLException ex) {
                    connection.rollback();
                    throw ex;
                } finally {
                    connection.setAutoCommit(true);
                }
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to cancel booking", ex);
            }
        }

        static Map<String, Object> getStats() {
            Map<String, Object> stats = new LinkedHashMap<>();
            stats.put("users", scalarInt("SELECT COUNT(*) FROM users"));
            stats.put("rides", scalarInt("SELECT COUNT(*) FROM rides"));
            stats.put("activeBookings", scalarInt("SELECT COUNT(*) FROM bookings WHERE status = 'CONFIRMED'"));
            stats.put("availableSeats", scalarInt("SELECT COALESCE(SUM(available_seats), 0) FROM rides"));
            return stats;
        }

        private static int scalarInt(String sql) {
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet resultSet = statement.executeQuery()) {
                return resultSet.getInt(1);
            } catch (SQLException ex) {
                throw new RuntimeException("Unable to read stats", ex);
            }
        }

        private static Map<String, Object> rideFromResultSet(ResultSet resultSet) throws SQLException {
            Map<String, Object> ride = new LinkedHashMap<>();
            ride.put("id", resultSet.getInt("id"));
            ride.put("source", resultSet.getString("source"));
            ride.put("destination", resultSet.getString("destination"));
            ride.put("totalSeats", resultSet.getInt("total_seats"));
            ride.put("availableSeats", resultSet.getInt("available_seats"));
            ride.put("fare", resultSet.getDouble("fare"));
            ride.put("departureTime", resultSet.getString("departure_time"));
            ride.put("ownerId", resultSet.getInt("owner_id"));
            ride.put("ownerName", resultSet.getString("owner_name"));
            ride.put("createdAt", resultSet.getString("created_at"));
            return ride;
        }

        private static void seedDemoData() {
            int users = scalarInt("SELECT COUNT(*) FROM users");
            if (users > 0) {
                return;
            }

            UserRecord demoDriver = createUser("Demo Driver", "driver@rideflow.app", BCrypt.hashpw("password123", BCrypt.gensalt(12)));
            UserRecord demoRider = createUser("Demo Rider", "rider@rideflow.app", BCrypt.hashpw("password123", BCrypt.gensalt(12)));

            createRide(demoDriver.id(), "Noida", "Delhi", 3, 180.0, "2026-04-08T09:00");
            createRide(demoDriver.id(), "Delhi", "Gurugram", 2, 120.0, "2026-04-08T11:00");
            createRide(demoRider.id(), "Jaipur", "Agra", 4, 350.0, "2026-04-09T07:30");
        }

        record UserRecord(int id, String name, String email, String passwordHash) {
            Map<String, Object> toPublicMap() {
                Map<String, Object> user = new LinkedHashMap<>();
                user.put("id", id);
                user.put("name", name);
                user.put("email", email);
                return user;
            }
        }
    }

    record ActionResult(int httpCode, Map<String, Object> payload) {
        static ActionResult success(String text) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("message", text);
            return new ActionResult(200, payload);
        }

        static ActionResult error(int status, String text) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("message", text);
            return new ActionResult(status, payload);
        }
    }
}

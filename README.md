# RideFlow: Full-Stack Ride Booking Website

RideFlow is a modern ride booking web platform built with Java and SQLite.

This repository started as a console-based prototype and has now been upgraded into a complete website with:

- Secure authentication
- Ride publishing and search
- Real-time seat booking and cancellation
- Persistent relational storage (SQLite)
- Premium responsive UI/UX

No Firebase is used in this project.

## Why This Project

The goal is to provide an end-to-end ride booking application that is production-style in structure while still easy to run locally for learning, demos, and further extension.

## Key Features

- Account creation and login with encrypted passwords (BCrypt)
- Token-based session authentication
- Publish rides with route, fare, seats, and departure time
- Search rides by source, destination, and required seats
- Seat-aware booking with transaction-safe updates
- Booking cancellation with automatic seat restoration
- Live dashboard stats (users, rides, bookings, open seats)
- Mobile-friendly, animated, polished frontend
- REST API backend with clean JSON responses

## Tech Stack

### Backend
- Java 17
- Spark Java (REST + static file serving)
- SQLite (local persistent database)
- JDBC
- Gson
- BCrypt

### Frontend
- HTML5
- CSS3 (custom design system, responsive layout, motion)
- Vanilla JavaScript (no framework dependency)

### Build Tool
- Maven

## Architecture Overview

- Frontend (single-page style UI) calls backend APIs under `/api/*`
- Backend handles auth, rides, bookings, and statistics
- Data is stored in `ride_booking.db` (SQLite file)
- Static UI is served directly by Spark from `src/main/resources/public`

## Project Structure

```text
Ride_Booking/
├── pom.xml
├── README.md
├── src/
│   ├── main/
│   │   ├── java/com/ridebooking/
│   │   │   └── App.java
│   │   └── resources/public/
│   │       ├── index.html
│   │       ├── styles.css
│   │       └── app.js
│   ├── Booking.java
│   ├── DBConnection.java
│   ├── Main.java
│   ├── Ride.java
│   ├── RideBookingSystem.java
│   └── User.java
└── .gitignore
```

Note: Legacy console classes are still present in `src/` for reference, while the new website uses Maven-standard `src/main/...` structure.

## Getting Started

### Prerequisites

- Java 17 or higher

No global Maven installation is required because this project includes Maven Wrapper.

Check installed Java version:

```bash
java -version
```

### Run Locally

1. Install dependencies and run the server:

```bash
# Windows
mvnw.cmd clean compile exec:java -Dexec.mainClass=com.ridebooking.App

# macOS / Linux
./mvnw clean compile exec:java -Dexec.mainClass=com.ridebooking.App
```

2. Open your browser:

```text
http://localhost:4567
```

### Build Runnable Jar

```bash
# Windows
mvnw.cmd clean package
java -jar target/ride-booking-web-1.0.0.jar

# macOS / Linux
./mvnw clean package
java -jar target/ride-booking-web-1.0.0.jar
```

## Demo Accounts (Auto-Seeded)

On first startup, sample users and rides are seeded automatically.

- Driver: `driver@rideflow.app` / `password123`
- Rider: `rider@rideflow.app` / `password123`

## API Summary

### Authentication
- `POST /api/auth/signup`
- `POST /api/auth/login`
- `GET /api/auth/me`
- `POST /api/auth/logout`

### Rides
- `GET /api/rides`
- `POST /api/rides`
- `POST /api/rides/:id/book`

### Bookings
- `GET /api/bookings/me`
- `DELETE /api/bookings/:id`

### Stats
- `GET /api/stats`

## Data Model

### users
- id
- name
- email (unique)
- password_hash
- created_at

### rides
- id
- source
- destination
- total_seats
- available_seats
- fare
- departure_time
- owner_id
- created_at

### bookings
- id
- ride_id
- user_id
- seats_booked
- total_fare
- status (CONFIRMED / CANCELLED)
- created_at

### sessions
- token
- user_id
- expires_at
- created_at

## UX Highlights

- Intentional typography with custom fonts
- Non-flat atmospheric background and animated blobs
- Soft glass-like card surfaces and elevation
- Dynamic state-driven booking and authentication views
- Responsive layout for desktop, tablet, and mobile
- Toast notifications for clear user feedback

## Security and Validation

- Passwords hashed with BCrypt
- Token sessions required for protected actions
- Request validation for required fields and numeric constraints
- Transactional booking/cancellation to prevent seat mismatch

## Common Troubleshooting

### Port already in use
Set a different port:

```bash
set PORT=8080
mvnw.cmd clean compile exec:java -Dexec.mainClass=com.ridebooking.App
```

### Database reset
Delete `ride_booking.db` and restart the app to recreate schema and demo data.

## Future Enhancements

- Ride history analytics per user
- Driver ratings and reviews
- Route matching recommendations
- Payment integration
- Admin moderation dashboard
- Automated test suite (API + UI)

## License

Use this project for learning and portfolio purposes. Add your preferred license before public distribution.

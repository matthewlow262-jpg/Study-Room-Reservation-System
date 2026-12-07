
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

public class ReservationManager {

    public static class Reservation {
        public final int id;
        public final String studentEmail;
        public final int roomId;
        public final LocalDateTime start;
        public final LocalDateTime end;
        public boolean cancelled;

        public Reservation(int id, String studentEmail, int roomId,
                           LocalDateTime start, LocalDateTime end) {
            this.id = id;
            this.studentEmail = studentEmail;
            this.roomId = roomId;
            this.start = start;
            this.end = end;
            this.cancelled = false;
        }

        @Override
        public String toString() {
            return "Reservation #" + id
                    + " | Room " + roomId
                    + " | " + start
                    + " to " + end
                    + " | " + (cancelled ? "CANCELLED" : "ACTIVE");
        }
    }

    private final List<Reservation> reservations = new ArrayList<>();
    private int nextId = 1;
    private final Path dataFile;

    // In-memory manager for automated tests.
    public ReservationManager() {
        this.dataFile = null;
    }

    // Persistent manager for the application.
    public ReservationManager(Path dataFile) {
        if (dataFile == null) {
            throw new IllegalArgumentException("Data file is required.");
        }

        this.dataFile = dataFile;
        loadReservations();
    }

    public synchronized Reservation reserve(
            String studentEmail, int roomId,
            LocalDateTime start, LocalDateTime end) {

        if (studentEmail == null || studentEmail.isBlank()) {
            throw new IllegalArgumentException("Student email is required.");
        }

        if (roomId < 1) {
            throw new IllegalArgumentException(
                    "Room ID must be positive.");
        }

        if (start == null || end == null || !start.isBefore(end)) {
            throw new IllegalArgumentException("Invalid reservation time.");
        }

        if (start.getMinute() != 0 || end.getMinute() != 0
                || start.getSecond() != 0 || end.getSecond() != 0
                || start.getNano() != 0 || end.getNano() != 0) {
            throw new IllegalArgumentException(
                    "Reservations must start and end on the hour.");
        }

        if (!start.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException(
                    "Reservation must be in the future.");
        }

        for (Reservation existing : reservations) {
            if (!existing.cancelled
                    && existing.roomId == roomId
                    && start.isBefore(existing.end)
                    && end.isAfter(existing.start)) {
                throw new IllegalStateException(
                        "Room is already reserved during this time.");
            }
        }

        Reservation reservation = new Reservation(
                nextId,
                studentEmail.trim().toLowerCase(),
                roomId,
                start,
                end
        );

        nextId++;
        reservations.add(reservation);

        try {
            saveReservations();
        } catch (RuntimeException e) {
            reservations.remove(reservation);
            nextId--;
            throw e;
        }

        return reservation;
    }

    public synchronized List<Reservation> getReservations(
            String studentEmail) {

        if (studentEmail == null || studentEmail.isBlank()) {
            throw new IllegalArgumentException(
                    "Student email is required.");
        }

        List<Reservation> result = new ArrayList<>();

        for (Reservation reservation : reservations) {
            if (reservation.studentEmail.equalsIgnoreCase(
                    studentEmail.trim())) {
                result.add(reservation);
            }
        }

        return result;
    }

    // Returns reservations for all students.
    // Used by manager reports and room removal protection.
    public synchronized List<Reservation> getAllReservations() {
        return new ArrayList<>(reservations);
    }

    public synchronized boolean cancel(
            int reservationId, String studentEmail) {

        if (studentEmail == null || studentEmail.isBlank()) {
            return false;
        }

        for (Reservation reservation : reservations) {
            if (reservation.id == reservationId
                    && reservation.studentEmail.equalsIgnoreCase(
                            studentEmail.trim())
                    && !reservation.cancelled) {

                reservation.cancelled = true;

                try {
                    saveReservations();
                } catch (RuntimeException e) {
                    reservation.cancelled = false;
                    throw e;
                }

                return true;
            }
        }

        return false;
    }

    // Cancelled reservations do not block availability.
    public synchronized boolean isRoomAvailable(
            int roomId, LocalDateTime start, LocalDateTime end) {

        if (roomId < 1) {
            throw new IllegalArgumentException(
                    "Room ID must be positive.");
        }

        if (start == null || end == null || !start.isBefore(end)) {
            throw new IllegalArgumentException("Invalid time range.");
        }

        if (!start.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException(
                    "Start time must be in the future.");
        }

        for (Reservation existing : reservations) {
            if (!existing.cancelled
                    && existing.roomId == roomId
                    && start.isBefore(existing.end)
                    && end.isAfter(existing.start)) {
                return false;
            }
        }

        return true;
    }

    private synchronized void loadReservations() {
        if (dataFile == null || !Files.exists(dataFile)) {
            return;
        }

        try {
            List<String> lines = Files.readAllLines(dataFile);

            for (String line : lines) {
                if (line.isBlank()) {
                    continue;
                }

                String[] parts = line.split("\\|", -1);

                if (parts.length != 6) {
                    throw new IllegalStateException(
                            "Invalid reservation record: " + line);
                }

                int id = Integer.parseInt(parts[0]);
                String email = parts[1];
                int roomId = Integer.parseInt(parts[2]);

                LocalDateTime start =
                        LocalDateTime.parse(parts[3]);

                LocalDateTime end =
                        LocalDateTime.parse(parts[4]);

                if (!parts[5].equals("true")
                        && !parts[5].equals("false")) {
                    throw new IllegalStateException(
                            "Invalid cancellation status: " + line);
                }

                boolean cancelled =
                        Boolean.parseBoolean(parts[5]);

                Reservation reservation = new Reservation(
                        id, email, roomId, start, end);

                reservation.cancelled = cancelled;
                reservations.add(reservation);

                nextId = Math.max(nextId, id + 1);
            }

        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException(
                    "Failed to load reservations.", e);
        }
    }

    private synchronized void saveReservations() {
        if (dataFile == null) {
            return;
        }

        List<String> lines = new ArrayList<>();

        for (Reservation reservation : reservations) {
            lines.add(
                    reservation.id + "|"
                    + reservation.studentEmail + "|"
                    + reservation.roomId + "|"
                    + reservation.start + "|"
                    + reservation.end + "|"
                    + reservation.cancelled
            );
        }

        try {
            Path parent = dataFile.getParent();

            if (parent != null) {
                Files.createDirectories(parent);
            }

            Files.write(dataFile, lines);

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Failed to save reservations.", e);
        }
    }
}

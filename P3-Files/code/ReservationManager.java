import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class ReservationManager {

    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public static class Room {
        public final int id;
        public String name;
        public int capacity;

        public Room(int id, String name, int capacity) {
            this.id = id;
            this.name = name;
            this.capacity = capacity;
        }

        @Override
        public String toString() {
            return name + " (ID " + id + ", seats " + capacity + ")";
        }
    }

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

        String endTimeText() {
            if (end.toLocalTime().equals(LocalTime.MIDNIGHT)
                    && end.toLocalDate().equals(start.toLocalDate().plusDays(1))) {
                return "24:00";
            }
            return end.format(FILE_TIME);
        }

        @Override
        public String toString() {
            return "Reservation #" + id
                    + " | Room " + roomId
                    + " | " + start.format(DISPLAY_DATE)
                    + " " + start.format(FILE_TIME)
                    + "-" + endTimeText()
                    + " | " + (cancelled ? "CANCELLED" : "ACTIVE");
        }
    }

    private final List<Reservation> reservations = new ArrayList<>();
    private final Map<Integer, Room> rooms = new TreeMap<>();
    private final Path dataFile;
    private int nextId = 1;
    private int nextRoomId = 1;

    public ReservationManager() {
        this(null);
    }

    public ReservationManager(Path dataFile) {
        this.dataFile = dataFile;

        boolean roomsLoaded = false;
        if (dataFile != null && Files.exists(dataFile)) {
            try {
                roomsLoaded = load();
            } catch (IOException e) {
                System.err.println("Could not read " + dataFile + ": " + e.getMessage());
            }
        }

        if (!roomsLoaded) {
            int[] capacities = {2, 4, 4, 6, 8, 10};
            for (int i = 0; i < capacities.length; i++) {
                rooms.put(i + 1, new Room(i + 1, "Room " + (i + 1), capacities[i]));
            }
        }

        int maxId = 0;
        int maxRoom = 0;
        for (Reservation r : reservations) {
            maxId = Math.max(maxId, r.id);
            maxRoom = Math.max(maxRoom, r.roomId);
        }
        for (int id : rooms.keySet()) {
            maxRoom = Math.max(maxRoom, id);
        }
        nextId = maxId + 1;
        nextRoomId = maxRoom + 1;

        save();
    }

    public synchronized Reservation reserve(
            String studentEmail, int roomId,
            LocalDateTime start, LocalDateTime end) {

        if (studentEmail == null || studentEmail.isBlank()) {
            throw new IllegalArgumentException("Student email is required.");
        }

        if (!rooms.containsKey(roomId)) {
            throw new IllegalArgumentException("Room " + roomId + " does not exist.");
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

        LocalDate startDay = start.toLocalDate();
        boolean sameDay = end.toLocalDate().equals(startDay);
        boolean endsAtMidnight = end.toLocalTime().equals(LocalTime.MIDNIGHT)
                && end.toLocalDate().equals(startDay.plusDays(1));
        if (!sameDay && !endsAtMidnight) {
            throw new IllegalArgumentException(
                    "Reservation must be within a single day (it may end at midnight).");
        }

        if (!start.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Reservation must be in the future.");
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
                nextId++, studentEmail.trim().toLowerCase(),
                roomId, start, end);

        reservations.add(reservation);
        save();
        return reservation;
    }

    public synchronized List<Reservation> getReservations(String studentEmail) {
        if (studentEmail == null || studentEmail.isBlank()) {
            throw new IllegalArgumentException("Student email is required.");
        }

        List<Reservation> result = new ArrayList<>();

        for (Reservation reservation : reservations) {
            if (reservation.studentEmail.equalsIgnoreCase(studentEmail.trim())) {
                result.add(reservation);
            }
        }

        return result;
    }

    public synchronized List<Reservation> getAllReservations() {
        List<Reservation> result = new ArrayList<>(reservations);
        result.sort(Comparator.comparing((Reservation r) -> r.start)
                .thenComparingInt(r -> r.id));
        return result;
    }

    public synchronized boolean cancel(int reservationId, String studentEmail) {
        if (studentEmail == null || studentEmail.isBlank()) {
            return false;
        }

        for (Reservation reservation : reservations) {
            if (reservation.id == reservationId
                    && reservation.studentEmail.equalsIgnoreCase(studentEmail.trim())
                    && !reservation.cancelled) {
                reservation.cancelled = true;
                save();
                return true;
            }
        }

        return false;
    }

    // Checks whether a room is available during a requested time range.
    // Cancelled reservations do not block availability.
    public synchronized boolean isRoomAvailable(
            int roomId, LocalDateTime start, LocalDateTime end) {

        if (!rooms.containsKey(roomId)) {
            throw new IllegalArgumentException("Room " + roomId + " does not exist.");
        }

        if (start == null || end == null || !start.isBefore(end)) {
            throw new IllegalArgumentException("Invalid time range.");
        }

        if (!start.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Start time must be in the future.");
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

    public synchronized List<Room> getRooms() {
        List<Room> copy = new ArrayList<>();
        for (Room room : rooms.values()) {
            copy.add(new Room(room.id, room.name, room.capacity));
        }
        return copy;
    }

    public synchronized boolean roomExists(int roomId) {
        return rooms.containsKey(roomId);
    }

    public synchronized Room addRoom(String name, int capacity) {
        validateRoomDetails(name, capacity);
        Room room = new Room(nextRoomId++, name.trim(), capacity);
        rooms.put(room.id, room);
        save();
        return new Room(room.id, room.name, room.capacity);
    }

    public synchronized Room editRoom(int roomId, String newName, Integer newCapacity) {
        Room room = rooms.get(roomId);
        if (room == null) {
            throw new IllegalArgumentException("Room " + roomId + " does not exist.");
        }

        String name = (newName == null || newName.isBlank()) ? room.name : newName.trim();
        int capacity = newCapacity == null ? room.capacity : newCapacity;
        validateRoomDetails(name, capacity);

        room.name = name;
        room.capacity = capacity;
        save();
        return new Room(room.id, room.name, room.capacity);
    }

    public synchronized void removeRoom(int roomId) {
        if (!rooms.containsKey(roomId)) {
            throw new IllegalArgumentException("Room " + roomId + " does not exist.");
        }

        LocalDateTime now = LocalDateTime.now();
        for (Reservation r : reservations) {
            if (!r.cancelled && r.roomId == roomId && r.end.isAfter(now)) {
                throw new IllegalStateException(
                        "Room has upcoming active reservations (e.g. #" + r.id
                        + "). Cancel them first.");
            }
        }

        rooms.remove(roomId);
        save();
    }

    private static void validateRoomDetails(String name, int capacity) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Room name is required.");
        }
        if (name.contains("\n") || name.contains("\r")) {
            throw new IllegalArgumentException("Room name must be a single line.");
        }
        if (capacity < 1 || capacity > 100) {
            throw new IllegalArgumentException("Capacity must be between 1 and 100.");
        }
    }

    public synchronized String usageReport() {
        int active = 0;
        int cancelled = 0;
        Map<Integer, double[]> perRoom = new TreeMap<>();
        Map<String, int[]> perStudent = new TreeMap<>();

        for (int id : rooms.keySet()) {
            perRoom.put(id, new double[3]);
        }

        for (Reservation r : reservations) {
            double[] room = perRoom.computeIfAbsent(r.roomId, k -> new double[3]);
            int[] student = perStudent.computeIfAbsent(r.studentEmail, k -> new int[2]);
            if (r.cancelled) {
                cancelled++;
                room[1]++;
                student[1]++;
            } else {
                active++;
                room[0]++;
                room[2] += Duration.between(r.start, r.end).toMinutes() / 60.0;
                student[0]++;
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("USAGE REPORT\n");
        sb.append("-------------------------------------------\n");
        sb.append(String.format("Total reservations : %d%n", reservations.size()));
        sb.append(String.format("Active             : %d%n", active));
        sb.append(String.format("Cancelled          : %d%n", cancelled));

        sb.append("\nBy room\n");
        sb.append(String.format("  %-22s %7s %9s %7s%n", "Room", "Active", "Cancelled", "Hours"));
        int topRoom = -1;
        double topCount = 0;
        for (Map.Entry<Integer, double[]> e : perRoom.entrySet()) {
            Room room = rooms.get(e.getKey());
            String label = room != null ? room.name : "Room " + e.getKey() + " (removed)";
            double[] s = e.getValue();
            sb.append(String.format("  %-22s %7d %9d %7.1f%n", label, (int) s[0], (int) s[1], s[2]));
            if (s[0] > topCount) {
                topCount = s[0];
                topRoom = e.getKey();
            }
        }
        if (topRoom != -1) {
            Room room = rooms.get(topRoom);
            sb.append("Most booked room: ")
              .append(room != null ? room.name : "Room " + topRoom + " (removed)")
              .append(" (").append((int) topCount).append(" active)\n");
        }

        sb.append("\nBy student\n");
        if (perStudent.isEmpty()) {
            sb.append("  (no reservations yet)\n");
        } else {
            sb.append(String.format("  %-28s %7s %9s%n", "Student", "Active", "Cancelled"));
            for (Map.Entry<String, int[]> e : perStudent.entrySet()) {
                sb.append(String.format("  %-28s %7d %9d%n",
                        e.getKey(), e.getValue()[0], e.getValue()[1]));
            }
        }
        return sb.toString();
    }

    private boolean load() throws IOException {
        List<String> lines = Files.readAllLines(dataFile, StandardCharsets.UTF_8);
        String section = null;
        boolean roomsFound = false;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            if (line.isEmpty() || line.startsWith("//") || line.startsWith("#")
                    || line.startsWith("*")) {
                continue;
            }

            try {
                if (line.startsWith("ROOM ")) {
                    String[] p = line.split("\\s+", 4);
                    int id = Integer.parseInt(p[1]);
                    int capacity = Integer.parseInt(p[2]);
                    String name = p.length > 3 ? p[3].trim() : "Room " + id;
                    rooms.put(id, new Room(id, name, capacity));
                    roomsFound = true;
                } else if (!Character.isDigit(line.charAt(0))) {
                    section = line.toLowerCase();
                } else {
                    if (section == null) {
                        throw new IllegalArgumentException("reservation before any student header");
                    }
                    String[] p = line.split("\\s+");
                    if (p.length != 6) {
                        throw new IllegalArgumentException("expected 6 fields");
                    }
                    int id = Integer.parseInt(p[0]);
                    int roomId = Integer.parseInt(p[1]);
                    LocalDate date = LocalDate.parse(p[2], FILE_DATE);
                    LocalDateTime start = date.atTime(LocalTime.parse(p[3], FILE_TIME));
                    LocalDateTime end = p[4].equals("24:00")
                            ? date.plusDays(1).atStartOfDay()
                            : date.atTime(LocalTime.parse(p[4], FILE_TIME));
                    Reservation r = new Reservation(id, section, roomId, start, end);
                    if (p[5].equalsIgnoreCase("CANCELLED")) {
                        r.cancelled = true;
                    } else if (!p[5].equalsIgnoreCase("ACTIVE")) {
                        throw new IllegalArgumentException("status must be ACTIVE or CANCELLED");
                    }
                    reservations.add(r);
                }
            } catch (RuntimeException e) {
                System.err.println("Skipping line " + (i + 1) + " of " + dataFile
                        + " (" + e.getMessage() + "): " + line);
            }
        }
        return roomsFound;
    }

    private void save() {
        if (dataFile == null) {
            return;
        }

        Map<String, List<Reservation>> byStudent = new TreeMap<>();
        for (Reservation r : reservations) {
            byStudent.computeIfAbsent(r.studentEmail, k -> new ArrayList<>()).add(r);
        }

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<Reservation>> e : byStudent.entrySet()) {
            sb.append(e.getKey()).append('\n');
            for (Reservation r : e.getValue()) {
                sb.append(r.id).append(' ')
                  .append(r.roomId).append(' ')
                  .append(r.start.format(FILE_DATE)).append(' ')
                  .append(r.start.format(FILE_TIME)).append(' ')
                  .append(r.endTimeText()).append(' ')
                  .append(r.cancelled ? "CANCELLED" : "ACTIVE").append('\n');
            }
            sb.append('\n');
        }

        sb.append("MANAGER\n");
        for (Room room : rooms.values()) {
            sb.append("ROOM ").append(room.id).append(' ')
              .append(room.capacity).append(' ')
              .append(room.name).append('\n');
        }

        try {
            Path temp = dataFile.resolveSibling(dataFile.getFileName() + ".tmp");
            Files.write(temp, sb.toString().getBytes(StandardCharsets.UTF_8));
            Files.move(temp, dataFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            System.err.println("Warning: could not save " + dataFile + ": " + e.getMessage());
        }
    }
}

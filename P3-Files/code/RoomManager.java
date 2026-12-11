
import java.util.ArrayList;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

public class RoomManager {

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
            return "Room " + id
                    + " | " + name
                    + " | Capacity: " + capacity;
        }
    }

    private final List<Room> rooms = new ArrayList<>();
    private final Path dataFile;
    private int nextId = 1;

    // In-memory manager for automated tests.
    public RoomManager() {
        this.dataFile = null;
        initializeDefaultRooms();
    }

    // Persistent manager for the application.
    public RoomManager(Path dataFile) {
        if (dataFile == null) {
            throw new IllegalArgumentException(
                    "Data file is required.");
        }

        this.dataFile = dataFile;

        if (Files.exists(dataFile)) {
            loadRooms();
        } else {
            initializeDefaultRooms();
            saveRooms();
        }
    }

    private void initializeDefaultRooms() {
        for (int i = 1; i <= 3; i++) {
            rooms.add(new Room(i, "A00" + i, 4));
        }
        for (int i = 4; i <= 6; i++) {
            rooms.add(new Room(i, "B00" + i, 6));
        }

        nextId = 7;
    }

    public synchronized List<Room> getRooms() {
        return new ArrayList<>(rooms);
    }

    public synchronized Room getRoom(int roomId) {
        for (Room room : rooms) {
            if (room.id == roomId) {
                return room;
            }
        }

        return null;
    }

    public synchronized Room addRoom(String name, int capacity) {
        validateRoom(name, capacity);

        Room room = new Room(nextId++, name.trim(), capacity);
        rooms.add(room);

        try {
            saveRooms();
        } catch (RuntimeException e) {
            rooms.remove(room);
            nextId--;
            throw e;
        }

        return room;
    }

    public synchronized boolean editRoom(
            int roomId, String name, int capacity) {

        validateRoom(name, capacity);

        Room room = getRoom(roomId);

        if (room == null) {
            return false;
        }

        String oldName = room.name;
        int oldCapacity = room.capacity;

        room.name = name.trim();
        room.capacity = capacity;

        try {
            saveRooms();
        } catch (RuntimeException e) {
            room.name = oldName;
            room.capacity = oldCapacity;
            throw e;
        }

        return true;
    }

    public synchronized boolean removeRoom(int roomId) {
        Room room = getRoom(roomId);

        if (room == null) {
            return false;
        }

        int index = rooms.indexOf(room);
        rooms.remove(room);

        try {
            saveRooms();
        } catch (RuntimeException e) {
            rooms.add(index, room);
            throw e;
        }

        return true;
    }

    private void validateRoom(String name, int capacity) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Room name cannot be empty.");
        }

        if (name.contains("|") || name.contains("\n")
                || name.contains("\r")) {
            throw new IllegalArgumentException(
                    "Room name contains invalid characters.");
        }

        if (capacity <= 0) {
            throw new IllegalArgumentException(
                    "Room capacity must be greater than zero.");
        }
    }

    private synchronized void loadRooms() {
        try {
            List<String> lines = Files.readAllLines(dataFile);

            int highestId = 0;
            Integer savedNextId = null;

            for (String line : lines) {
                if (line.isBlank()) {
                    continue;
                }

                // New format: stores the next available room ID.
                if (line.startsWith("NEXT_ID|")) {
                    if (savedNextId != null) {
                        throw new IllegalStateException(
                                "Duplicate NEXT_ID record.");
                    }

                    savedNextId = Integer.parseInt(
                            line.substring("NEXT_ID|".length()));

                    continue;
                }

                // Existing room format: id|name|capacity
                String[] parts = line.split("\\|", -1);

                if (parts.length != 3) {
                    throw new IllegalStateException(
                            "Invalid room record: " + line);
                }

                int id = Integer.parseInt(parts[0]);
                String name = parts[1];
                int capacity = Integer.parseInt(parts[2]);

                validateRoom(name, capacity);

                if (id <= 0 || getRoom(id) != null) {
                    throw new IllegalStateException(
                            "Invalid or duplicate room ID: " + id);
                }

                rooms.add(new Room(id, name, capacity));
                highestId = Math.max(highestId, id);
            }

            int minimumNextId = Math.max(7, highestId + 1);

            // Supports old rooms.txt files without NEXT_ID.
            if (savedNextId == null) {
                nextId = minimumNextId;
            } else {
                if (savedNextId < minimumNextId) {
                    throw new IllegalStateException(
                            "Invalid NEXT_ID value.");
                }

                nextId = savedNextId;
            }

        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException(
                    "Failed to load rooms.", e);
        }
    }

    private synchronized void saveRooms() {
        if (dataFile == null) {
            return;
        }

        List<String> lines = new ArrayList<>();

        // Persist the next ID so deleted IDs are never reused.
        lines.add("NEXT_ID|" + nextId);

        for (Room room : rooms) {
            lines.add(room.id + "|"
                    + room.name + "|"
                    + room.capacity);
        }

        try {
            Path parent = dataFile.getParent();

            if (parent != null) {
                Files.createDirectories(parent);
            }

            Files.write(dataFile, lines);

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Failed to save rooms.", e);
        }
    }
}

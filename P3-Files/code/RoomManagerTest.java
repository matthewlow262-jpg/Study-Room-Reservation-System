
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

public class RoomManagerTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("PASS: " + name);
        } else {
            failed++;
            System.out.println("FAIL: " + name);
        }
    }

    private static void expectInvalid(
            String name, Runnable action) {

        try {
            action.run();
            check(name, false);
        } catch (IllegalArgumentException e) {
            check(name, true);
        }
    }

    public static void main(String[] args) throws IOException {

        // T1: Default room inventory
        RoomManager manager = new RoomManager();

        check("T1 default six rooms",
                manager.getRooms().size() == 6);

        // T2: Add a room
        RoomManager.Room room =
                manager.addRoom("Group Study Room", 8);

        check("T2 add room",
                room.id == 7
                && manager.getRoom(7) != null);

        // T3: Edit room details
        boolean edited =
                manager.editRoom(7, "Updated Room", 10);

        check("T3 edit room",
                edited
                && manager.getRoom(7).name.equals("Updated Room")
                && manager.getRoom(7).capacity == 10);

        // T4: Remove a room
        boolean removed = manager.removeRoom(7);

        check("T4 remove room",
                removed && manager.getRoom(7) == null);

        // T5: Reject nonexistent room removal
        check("T5 nonexistent room removal",
                !manager.removeRoom(999));

        // T6: Reject empty room name
        expectInvalid("T6 empty room name", () ->
                manager.addRoom("   ", 4));

        // T7: Reject invalid capacity
        expectInvalid("T7 invalid capacity", () ->
                manager.addRoom("Invalid Room", 0));

        // T8: Reject invalid characters
        expectInvalid("T8 invalid room name characters", () ->
                manager.addRoom("Room|Invalid", 4));

        // T9: Reject invalid edits
        expectInvalid("T9 invalid edit capacity", () ->
                manager.editRoom(1, "Study Room", -2));

        // T10: Room IDs aren't reused in memory
        RoomManager.Room next =
                manager.addRoom("Another Room", 4);

        check("T10 unique room IDs",
                next.id == 8);

        // Persistent storage tests
        Path tempDir =
                Files.createTempDirectory("room-manager-test-");

        Path dataFile = tempDir.resolve("rooms.txt");

        try {
            // T11: Initial persistence
            RoomManager persistent =
                    new RoomManager(dataFile);

            check("T11 default rooms saved",
                    Files.exists(dataFile)
                    && persistent.getRooms().size() == 6);

            // T12: Added room survives restart
            RoomManager.Room added =
                    persistent.addRoom("Persistent Room", 12);

            RoomManager restarted =
                    new RoomManager(dataFile);

            check("T12 room persists after restart",
                    restarted.getRoom(added.id) != null
                    && restarted.getRoom(added.id).name
                            .equals("Persistent Room")
                    && restarted.getRoom(added.id).capacity == 12);

            // T13: Edited room survives restart
            restarted.editRoom(
                    added.id, "Edited Persistent Room", 6);

            RoomManager restartedAgain =
                    new RoomManager(dataFile);

            check("T13 edits persist after restart",
                    restartedAgain.getRoom(added.id) != null
                    && restartedAgain.getRoom(added.id).name
                            .equals("Edited Persistent Room")
                    && restartedAgain.getRoom(added.id).capacity == 6);

            // T14: Deleted room stays deleted
            restartedAgain.removeRoom(added.id);

            RoomManager afterDeletion =
                    new RoomManager(dataFile);

            check("T14 deletion persists after restart",
                    afterDeletion.getRoom(added.id) == null);

            // T15: Deleted IDs never get reused
            RoomManager.Room newRoom =
                    afterDeletion.addRoom("New Room", 4);

            check("T15 deleted ID not reused",
                    newRoom.id > added.id);

            // T16: NEXT_ID persists correctly
            String savedData =
                    Files.readString(dataFile);

            check("T16 next ID metadata saved",
                    savedData.contains(
                            "NEXT_ID|" + (newRoom.id + 1)));

            // T17: Legacy file compatibility
            Path legacyFile =
                    tempDir.resolve("legacy-rooms.txt");

            Files.writeString(legacyFile,
                    "1|Study Room 1|4\n"
                    + "2|Study Room 2|4\n"
                    + "7|Legacy Room|8\n");

            RoomManager legacy =
                    new RoomManager(legacyFile);

            RoomManager.Room legacyAdded =
                    legacy.addRoom("New Legacy Room", 4);

            check("T17 legacy file compatibility",
                    legacyAdded.id == 8);

        } finally {
            Files.deleteIfExists(dataFile);
            Files.deleteIfExists(
                    tempDir.resolve("legacy-rooms.txt"));
            Files.deleteIfExists(tempDir);
        }

        System.out.println();
        System.out.println("================================");
        System.out.println("Tests passed: " + passed);
        System.out.println("Tests failed: " + failed);
        System.out.println("================================");

        if (failed > 0) {
            System.exit(1);
        }
    }
}

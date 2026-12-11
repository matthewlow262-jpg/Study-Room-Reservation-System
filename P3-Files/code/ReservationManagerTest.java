import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

public class ReservationManagerTest {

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

    public static void main(String[] args) throws InterruptedException {

        LocalDateTime start = LocalDateTime.now()
                .plusDays(2)
                .withHour(14)
                .withMinute(0)
                .withSecond(0)
                .withNano(0);

        LocalDateTime end = start.plusHours(1);

        ReservationManager manager = new ReservationManager();

        // T1: Valid booking
        ReservationManager.Reservation first =
                manager.reserve("student@utdallas.edu", 1, start, end);

        check("T1 valid booking",
                first != null && first.id == 1);

        // T2: Overlapping booking rejected
        boolean overlapRejected = false;
        try {
            manager.reserve("student2@utdallas.edu", 1,
                    start, end.plusHours(1));
        } catch (IllegalStateException e) {
            overlapRejected = true;
        }
        check("T2 overlapping booking rejected", overlapRejected);

        // T3: Adjacent booking allowed
        ReservationManager.Reservation adjacent =
                manager.reserve("student2@utdallas.edu", 1,
                        end, end.plusHours(1));

        check("T3 adjacent booking allowed", adjacent != null);

        // T4: Same time, different room allowed
        ReservationManager.Reservation differentRoom =
                manager.reserve("student2@utdallas.edu", 2, start, end);

        check("T4 different room allowed", differentRoom != null);

        // T5: Owner can cancel
        boolean cancelled =
                manager.cancel(first.id, "student@utdallas.edu");

        check("T5 owner cancellation",
                cancelled && first.cancelled);

        // T6: Other student cannot cancel
        boolean unauthorized =
                manager.cancel(adjacent.id, "student@utdallas.edu");

        check("T6 unauthorized cancellation rejected",
                !unauthorized && !adjacent.cancelled);

        // T7: Invalid time rejected
        boolean invalidTimeRejected = false;
        try {
            manager.reserve("student@utdallas.edu", 3, end, start);
        } catch (IllegalArgumentException e) {
            invalidTimeRejected = true;
        }

        check("T7 invalid time rejected", invalidTimeRejected);

        // T8: Concurrent reservations
        ReservationManager concurrentManager = new ReservationManager();

        int threadCount = 20;
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch go = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threadCount);

        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        AtomicInteger errors = new AtomicInteger();

        List<Thread> threads = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            final int studentNumber = i;

            Thread thread = new Thread(() -> {
                ready.countDown();

                try {
                    go.await();

                    concurrentManager.reserve(
                            "student" + studentNumber + "@utdallas.edu",
                            4, start, end);

                    successes.incrementAndGet();

                } catch (IllegalStateException e) {
                    conflicts.incrementAndGet();

                } catch (Exception e) {
                    errors.incrementAndGet();

                } finally {
                    done.countDown();
                }
            });

            threads.add(thread);
            thread.start();
        }

        ready.await();
        go.countDown();
        done.await();

        check("T8 concurrent booking protection",
                successes.get() == 1
                        && conflicts.get() == 19
                        && errors.get() == 0);

        // T9: Empty room is available
        ReservationManager availabilityManager = new ReservationManager();

        check("T9 empty room available",
                availabilityManager.isRoomAvailable(1, start, end));

        // T10: Overlapping reservation blocks availability
        ReservationManager.Reservation availabilityBooking =
                availabilityManager.reserve(
                        "student@utdallas.edu", 1, start, end);

        check("T10 reserved room unavailable",
                !availabilityManager.isRoomAvailable(
                        1, start, end.plusHours(1)));

        // T11: Cancellation restores availability
        availabilityManager.cancel(
                availabilityBooking.id, "student@utdallas.edu");

        check("T11 cancelled room available again",
                availabilityManager.isRoomAvailable(1, start, end));

        // T12: Invalid search range rejected
        boolean invalidSearchRejected = false;

        try {
            availabilityManager.isRoomAvailable(1, end, start);
        } catch (IllegalArgumentException e) {
            invalidSearchRejected = true;
        }

        check("T12 invalid search rejected", invalidSearchRejected);
	
	// T13: Minute-based booking rejected
boolean minuteRejected = false;
try {
    manager.reserve("student@utdallas.edu", 3,
            start.plusMinutes(30), end.plusMinutes(30));
} catch (IllegalArgumentException e) {
    minuteRejected = true;
}
check("T13 minute-based booking rejected", minuteRejected);

// T14: Multi-hour booking allowed
ReservationManager.Reservation multiHour =
        manager.reserve("student@utdallas.edu", 3,
                start, start.plusHours(3));

check("T14 multi-hour booking allowed", multiHour != null);

// T15: Nonzero seconds rejected
boolean secondsRejected = false;
try {
    manager.reserve("student@utdallas.edu", 5,
            start.plusSeconds(30), end);
} catch (IllegalArgumentException e) {
    secondsRejected = true;
}
check("T15 seconds-based booking rejected", secondsRejected);

        // T16: Reservation spanning two days (not ending at midnight) rejected
        boolean multiDayRejected = false;
        try {
            manager.reserve("student@utdallas.edu", 6,
                    start.withHour(23), start.plusDays(1).withHour(1));
        } catch (IllegalArgumentException e) {
            multiDayRejected = true;
        }
        check("T16 multi-day booking rejected", multiDayRejected);

        // T17: Reservation ending at midnight allowed
        ReservationManager.Reservation toMidnight =
                manager.reserve("student@utdallas.edu", 6,
                        start.withHour(23), start.plusDays(1).withHour(0));
        check("T17 booking ending at midnight allowed", toMidnight != null);

        // T18: Unknown room rejected
        boolean unknownRoomRejected = false;
        try {
            manager.reserve("student@utdallas.edu", 99, start, end);
        } catch (IllegalArgumentException e) {
            unknownRoomRejected = true;
        }
        check("T18 unknown room rejected", unknownRoomRejected);

        // T19: Add and edit room
        ReservationManager roomManager = new ReservationManager();
        ReservationManager.Room added = roomManager.addRoom("Quiet Room", 3);
        roomManager.editRoom(added.id, "Silent Room", 5);
        ReservationManager.Room edited = null;
        for (ReservationManager.Room r : roomManager.getRooms()) {
            if (r.id == added.id) edited = r;
        }
        check("T19 add and edit room",
                added.id == 7 && edited != null
                        && edited.name.equals("Silent Room") && edited.capacity == 5);

        // T20: New room can be reserved
        ReservationManager.Reservation newRoomBooking =
                roomManager.reserve("student@utdallas.edu", added.id, start, end);
        check("T20 new room reservable", newRoomBooking != null);

        // T21: Cannot remove room with upcoming reservation; can after cancel
        boolean removeBlocked = false;
        try {
            roomManager.removeRoom(added.id);
        } catch (IllegalStateException e) {
            removeBlocked = true;
        }
        roomManager.cancel(newRoomBooking.id, "student@utdallas.edu");
        roomManager.removeRoom(added.id);
        check("T21 room removal protected by bookings",
                removeBlocked && !roomManager.roomExists(added.id));

        // T22: Removed room id is not reused
        check("T22 room ids not reused",
                roomManager.addRoom("Another", 2).id == 8);

        // T23: Persistence round trip
        try {
            java.nio.file.Path file = java.nio.file.Files.createTempFile("srrs-test", ".txt");
            java.nio.file.Files.delete(file);

            ReservationManager saved = new ReservationManager(file);
            ReservationManager.Reservation keep =
                    saved.reserve("student@utdallas.edu", 1, start, end);
            ReservationManager.Reservation drop =
                    saved.reserve("student2@utdallas.edu", 2, start, end);
            ReservationManager.Reservation late =
                    saved.reserve("student2@utdallas.edu", 3,
                            start.withHour(23), start.plusDays(1).withHour(0));
            saved.cancel(drop.id, "student2@utdallas.edu");
            saved.addRoom("Lab", 12);

            ReservationManager loaded = new ReservationManager(file);
            boolean restored = loaded.getAllReservations().size() == 3
                    && loaded.getReservations("student@utdallas.edu").get(0).id == keep.id
                    && loaded.getReservations("student2@utdallas.edu").get(0).cancelled
                    && loaded.getReservations("student2@utdallas.edu").get(1).end.equals(late.end)
                    && loaded.getRooms().size() == 7;
            check("T23 data persists across restart", restored);

            // T24: Ids continue and conflicts still enforced after reload
            boolean conflictAfterReload = false;
            try {
                loaded.reserve("student2@utdallas.edu", 1, start, end);
            } catch (IllegalStateException e) {
                conflictAfterReload = true;
            }
            ReservationManager.Reservation next =
                    loaded.reserve("student2@utdallas.edu", 4, start, end);
            check("T24 ids and conflicts after reload",
                    conflictAfterReload && next.id == 4);

            java.nio.file.Files.deleteIfExists(file);
        } catch (java.io.IOException e) {
            check("T23 data persists across restart", false);
        }

        // T25: Usage report counts
        String report = manager.usageReport();
        check("T25 usage report", report.contains("Total reservations")
                && report.contains("Cancelled") && report.contains("student@utdallas.edu"));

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

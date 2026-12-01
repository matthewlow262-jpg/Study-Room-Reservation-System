import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Scanner;

public class Main {

    private enum Role { STUDENT, MANAGER }

    private static final String STUDENT_EMAIL = "student@utdallas.edu";
    private static final String STUDENT_PASSWORD = "Password123";

    private static final String STUDENT2_EMAIL = "student2@utdallas.edu";
    private static final String STUDENT2_PASSWORD = "Password789";

    private static final String MANAGER_EMAIL = "manager@utdallas.edu";
    private static final String MANAGER_PASSWORD = "Password456";

    private static final ReservationManager reservationManager =
            new ReservationManager(Paths.get("data.txt"));

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static class User {
        final String email;
        final Role role;

        User(String email, Role role) {
            this.email = email;
            this.role = role;
        }
    }

    private static class InputEnded extends RuntimeException {
    }

    private static String ask(Scanner scanner, String prompt) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            throw new InputEnded();
        }
        return scanner.nextLine();
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        System.out.println("=====================================");
        System.out.println("   STUDY ROOM RESERVATION SYSTEM");
        System.out.println("=====================================");

        try {
            while (true) {
                User user = login(scanner);

                if (user.role == Role.STUDENT) {
                    System.out.println("\nLogin successful! Welcome, student.");
                    studentMenu(scanner, user.email);
                } else {
                    System.out.println("\nLogin successful! Welcome, manager.");
                    managerMenu(scanner);
                }
            }
        } catch (InputEnded e) {
            System.out.println("\nNo more input. Exiting.");
        }

        scanner.close();
    }

    private static Role authenticate(String email, String password) {
        if (email == null || password == null) return null;

        email = email.trim();

        if (email.equalsIgnoreCase(STUDENT_EMAIL)
                && password.equals(STUDENT_PASSWORD)) {
            return Role.STUDENT;
        }

        if (email.equalsIgnoreCase(STUDENT2_EMAIL)
                && password.equals(STUDENT2_PASSWORD)) {
            return Role.STUDENT;
        }

        if (email.equalsIgnoreCase(MANAGER_EMAIL)
                && password.equals(MANAGER_PASSWORD)) {
            return Role.MANAGER;
        }

        return null;
    }

    private static User login(Scanner scanner) {
        while (true) {
            String email = ask(scanner, "Enter your UTD email: ").trim();
            String password = ask(scanner, "Enter your password: ");

            Role role = authenticate(email, password);

            if (role != null) {
                return new User(email.toLowerCase(), role);
            }

            System.out.println("Invalid username or password. Try again.");
        }
    }

    private static void showMenu(String title, String[] options) {
        int width = 37;
        String line = "=".repeat(width);

        System.out.println();
        System.out.println(line);
        System.out.println(center(title, width));
        System.out.println(line);

        for (int i = 0; i < options.length; i++) {
            System.out.println("  [" + (i + 1) + "] " + options[i]);
        }

        System.out.println("  [0] Log out");
        System.out.println(line);
    }

    private static String center(String text, int width) {
        int pad = Math.max(0, (width - text.length()) / 2);
        return " ".repeat(pad) + text;
    }

    private static void printRooms() {
        System.out.println("\nROOMS");
        System.out.println("-------------------------");
        for (ReservationManager.Room room : reservationManager.getRooms()) {
            System.out.println("  " + room);
        }
    }

    private static LocalDateTime askDateTime(Scanner scanner, String label) {
        return LocalDateTime.parse(
                ask(scanner, label + " (yyyy-MM-dd HH:mm): ").trim(), DATE_FORMAT);
    }

    private static void studentMenu(Scanner scanner, String email) {
        while (true) {
            showMenu("STUDENT MENU", new String[] {
                "Search available rooms",
                "Reserve a room",
                "View my reservations",
                "Cancel a reservation"
            });

            String choice = ask(scanner, "Choose an option: ").trim();

            switch (choice) {
                case "1":
                    searchAvailableRooms(scanner);
                    break;
                case "2":
                    reserveRoom(scanner, email);
                    break;
                case "3":
                    viewReservations(email);
                    break;
                case "4":
                    cancelReservation(scanner, email);
                    break;
                case "0":
                    System.out.println("Logged out.\n");
                    return;
                default:
                    System.out.println("Invalid option. Try again.");
            }
        }
    }

    private static void searchAvailableRooms(Scanner scanner) {
        try {
            LocalDateTime start = askDateTime(scanner, "Start");
            LocalDateTime end = askDateTime(scanner, "End");

            String capacityText = ask(scanner,
                    "Minimum capacity (press Enter for any): ").trim();
            int minCapacity = capacityText.isEmpty() ? 0 : Integer.parseInt(capacityText);

            System.out.println("\nROOM AVAILABILITY");
            System.out.println("-------------------------");

            int shown = 0;
            for (ReservationManager.Room room : reservationManager.getRooms()) {
                if (room.capacity < minCapacity) {
                    continue;
                }
                boolean available =
                        reservationManager.isRoomAvailable(room.id, start, end);

                System.out.println(room.name + " (ID " + room.id + ", seats "
                        + room.capacity + "): "
                        + (available ? "AVAILABLE" : "RESERVED"));
                shown++;
            }

            if (shown == 0) {
                System.out.println("No rooms match that capacity.");
            }

        } catch (NumberFormatException | DateTimeParseException e) {
            System.out.println("Invalid input format.");
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid search: " + e.getMessage());
        }
    }

    private static void reserveRoom(Scanner scanner, String email) {
        try {
            printRooms();
            int roomId = Integer.parseInt(ask(scanner, "\nEnter room ID: ").trim());

            LocalDateTime start = askDateTime(scanner, "Start");
            LocalDateTime end = askDateTime(scanner, "End");

            ReservationManager.Reservation reservation =
                    reservationManager.reserve(email, roomId, start, end);

            System.out.println("Reservation confirmed!");
            System.out.println(reservation);

        } catch (NumberFormatException | DateTimeParseException e) {
            System.out.println("Invalid input format.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.out.println("Reservation failed: " + e.getMessage());
        }
    }

    private static void viewReservations(String email) {
        List<ReservationManager.Reservation> reservations =
                reservationManager.getReservations(email);

        if (reservations.isEmpty()) {
            System.out.println("You have no reservations.");
            return;
        }

        System.out.println("\nYOUR RESERVATIONS");
        for (ReservationManager.Reservation reservation : reservations) {
            System.out.println(reservation);
        }
    }

    private static void cancelReservation(Scanner scanner, String email) {
        try {
            int id = Integer.parseInt(
                    ask(scanner, "Enter reservation ID to cancel: ").trim());

            if (reservationManager.cancel(id, email)) {
                System.out.println("Reservation cancelled successfully.");
            } else {
                System.out.println(
                        "Reservation not found, already cancelled, or you do not own it.");
            }

        } catch (NumberFormatException e) {
            System.out.println("Invalid reservation ID.");
        }
    }

    private static void managerMenu(Scanner scanner) {
        while (true) {
            showManagerMenu();

            String choice = ask(scanner, "Choose an option: ").trim();

            switch (choice) {
                case "1":
                    addRoom(scanner);
                    break;
                case "2":
                    editRoom(scanner);
                    break;
                case "3":
                    removeRoom(scanner);
                    break;
                case "4":
                    viewAllReservations();
                    break;
                case "5":
                    System.out.println();
                    System.out.print(reservationManager.usageReport());
                    break;
                case "0":
                    System.out.println("Logged out.\n");
                    return;
                default:
                    System.out.println("Invalid option. Try again.");
            }
        }
    }

    private static void addRoom(Scanner scanner) {
        try {
            String name = ask(scanner, "Room name: ").trim();
            int capacity = Integer.parseInt(ask(scanner, "Capacity: ").trim());

            ReservationManager.Room room = reservationManager.addRoom(name, capacity);
            System.out.println("Room added: " + room);

        } catch (NumberFormatException e) {
            System.out.println("Invalid capacity.");
        } catch (IllegalArgumentException e) {
            System.out.println("Could not add room: " + e.getMessage());
        }
    }

    private static void editRoom(Scanner scanner) {
        try {
            printRooms();
            int id = Integer.parseInt(ask(scanner, "\nEnter room ID to edit: ").trim());

            if (!reservationManager.roomExists(id)) {
                System.out.println("Room " + id + " does not exist.");
                return;
            }

            String name = ask(scanner, "New name (press Enter to keep): ").trim();
            String capacityText = ask(scanner, "New capacity (press Enter to keep): ").trim();
            Integer capacity = capacityText.isEmpty() ? null : Integer.valueOf(capacityText);

            ReservationManager.Room room = reservationManager.editRoom(id, name, capacity);
            System.out.println("Room updated: " + room);

        } catch (NumberFormatException e) {
            System.out.println("Invalid number.");
        } catch (IllegalArgumentException e) {
            System.out.println("Could not edit room: " + e.getMessage());
        }
    }

    private static void removeRoom(Scanner scanner) {
        try {
            printRooms();
            int id = Integer.parseInt(ask(scanner, "\nEnter room ID to remove: ").trim());

            if (!reservationManager.roomExists(id)) {
                System.out.println("Room " + id + " does not exist.");
                return;
            }

            String confirm = ask(scanner,
                    "Remove room " + id + "? Type yes to confirm: ").trim();
            if (!confirm.equalsIgnoreCase("yes")) {
                System.out.println("Removal cancelled.");
                return;
            }

            reservationManager.removeRoom(id);
            System.out.println("Room " + id + " removed.");

        } catch (NumberFormatException e) {
            System.out.println("Invalid room ID.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.out.println("Could not remove room: " + e.getMessage());
        }
    }

    private static void viewAllReservations() {
        List<ReservationManager.Reservation> all = reservationManager.getAllReservations();

        if (all.isEmpty()) {
            System.out.println("There are no reservations.");
            return;
        }

        System.out.println("\nALL RESERVATIONS");
        for (ReservationManager.Reservation reservation : all) {
            System.out.println(reservation + " | " + reservation.studentEmail);
        }
    }

    private static void showManagerMenu() {
        showMenu("MANAGER MENU", new String[] {
            "Add a room",
            "Edit a room",
            "Remove a room",
            "View all reservations",
            "Usage reports"
        });
    }
}

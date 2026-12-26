import java.io.*;
import java.net.Socket;
import java.time.LocalDate;

public class ManualClient {
    private static final BufferedReader keyboard =
            new BufferedReader(new InputStreamReader(System.in));

    public static void main(String[] args) throws IOException {
        try (Socket socket = new Socket("localhost", 5000);
             var in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             var out = new PrintWriter(socket.getOutputStream(), true)) {

            while (true) {
                System.out.println("\n1 = rezervare, 2 = confirmare, 0 = iesire");
                String option = ask("Optiune: ");
                if (option.equals("0")) break;

                String message;
                try {
                    if (option.equals("1")) {
                        // utilizatorul numara de la 1, serverul de la 0
                        int depot = number("Depou (1-3): ") - 1;
                        int destination = number("Destinatie (1-4): ") - 1;
                        int type = number("Vehicul (1=camion, 2=frigorific, 3=duba): ") - 1;
                        int weight = number("Greutate (tone): ");
                        message = "REQUEST 100 " + depot + " " + destination + " "
                                + type + " " + weight + " " + LocalDate.now();
                    } else if (option.equals("2")) {
                        message = "CONFIRM " + number("Numarul comenzii: ");
                    } else {
                        continue;
                    }
                } catch (NumberFormatException e) {
                    System.out.println("Trebuie un numar.");
                    continue;
                }

                out.println(message);
                String response = in.readLine();
                if (response == null || response.equals("SHUTDOWN")) {
                    System.out.println("Serverul s-a oprit.");
                    break;
                }
                System.out.println("Server: " + response);
            }
        }
    }

    private static String ask(String text) throws IOException {
        System.out.print(text);
        String line = keyboard.readLine();
        return line == null ? "0" : line.trim();
    }

    private static int number(String text) throws IOException {
        return Integer.parseInt(ask(text));
    }
}

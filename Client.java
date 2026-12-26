import java.io.*;
import java.net.Socket;
import java.time.LocalDate;
import java.util.Random;

public class Client {
    // Parametru: C (numarul de clienti simulati)
    public static void main(String[] args) {
        int c = Integer.parseInt(args[0]);
        for (int id = 1; id <= c; id++) {
            int clientId = id;
            new Thread(() -> run(clientId)).start();
        }
    }

    private static void run(int clientId) {
        Random random = new Random();
        try (Socket socket = new Socket("localhost", 5000);
             var in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             var out = new PrintWriter(socket.getOutputStream(), true)) {

            while (true) {
                int depot = random.nextInt(TransportService.DEPOTS);
                int destination = random.nextInt(TransportService.DESTINATIONS);
                int type = random.nextInt(TransportService.TYPES);
                int weight = 1 + random.nextInt(25);

                out.println("REQUEST " + clientId + " " + depot + " " + destination + " "
                        + type + " " + weight + " " + LocalDate.now());
                String response = in.readLine();
                if (response == null || response.equals("SHUTDOWN")) break;
                System.out.println("Client " + clientId + ": " + response);

                // Jumatate dintre rezervari sunt confirmate, restul expira
                if (response.startsWith("RESERVED") && random.nextBoolean()) {
                    out.println("CONFIRM " + response.split(" ")[1]);
                    response = in.readLine();
                    if (response == null || response.equals("SHUTDOWN")) break;
                    System.out.println("Client " + clientId + ": " + response);
                }

                Thread.sleep(3000);
            }
            System.out.println("Client " + clientId + ": serverul s-a oprit");
        } catch (IOException | InterruptedException e) {
            System.out.println("Client " + clientId + ": " + e.getMessage());
        }
    }
}

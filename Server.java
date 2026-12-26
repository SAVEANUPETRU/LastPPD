import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.LongAdder;

public class Server {
    private static TransportService service;
    private static ExecutorService pool;
    private static final Map<Socket, PrintWriter> clients = new ConcurrentHashMap<>();
    private static final LongAdder requests = new LongAdder();
    private static final LongAdder totalNanos = new LongAdder();

    // Parametri: P, interval audit (s), durata server (s), T_signing (s)
    public static void main(String[] args) throws Exception {
        int p = Integer.parseInt(args[0]);
        int auditSeconds = Integer.parseInt(args[1]);
        int runSeconds = Integer.parseInt(args[2]);
        int signingSeconds = Integer.parseInt(args[3]);

        service = new TransportService(Duration.ofSeconds(signingSeconds));
        pool = Executors.newFixedThreadPool(p);
        Path file = Path.of("audit_" + auditSeconds + "s.txt");
        Files.deleteIfExists(file);

        ServerSocket serverSocket = new ServerSocket(5000);
        new Thread(() -> acceptClients(serverSocket)).start();
        System.out.println("Server pornit pe portul 5000");

        ScheduledExecutorService auditor = Executors.newSingleThreadScheduledExecutor();
        auditor.scheduleAtFixedRate(() -> saveAudit(file),
                auditSeconds, auditSeconds, TimeUnit.SECONDS);

        Thread.sleep(runSeconds * 1000L);

        // Oprire
        serverSocket.close();
        pool.shutdown();
        pool.awaitTermination(5, TimeUnit.SECONDS);
        auditor.shutdown();
        auditor.awaitTermination(5, TimeUnit.SECONDS);
        saveAudit(file);

        for (var client : clients.entrySet()) {
            client.getValue().println("SHUTDOWN");
            client.getKey().close();
        }

        long n = requests.sum();
        System.out.println("Cereri procesate: " + n);
        System.out.println("Timp mediu de raspuns (ms): " + (n == 0 ? 0 : totalNanos.sum() / 1e6 / n));
        System.out.println("Throughput (cereri/s): " + (double) n / runSeconds);
    }

    private static void acceptClients(ServerSocket serverSocket) {
        try {
            while (true) {
                Socket socket = serverSocket.accept();
                new Thread(() -> readClient(socket)).start();
            }
        } catch (IOException e) {
            // socket inchis la oprirea serverului
        }
    }

    // Un thread doar citeste mesajele; prelucrarea se face in pool
    private static void readClient(Socket socket) {
        try (socket) {
            var in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            var out = new PrintWriter(socket.getOutputStream(), true);
            clients.put(socket, out);

            String line;
            while ((line = in.readLine()) != null) {
                String message = line;
                long start = System.nanoTime();
                CompletableFuture
                        .supplyAsync(() -> process(message), pool)
                        .exceptionally(e -> "ERROR")
                        .thenAccept(response -> {
                            out.println(response);
                            requests.increment();
                            totalNanos.add(System.nanoTime() - start);
                        });
            }
        } catch (IOException | RejectedExecutionException e) {
            // client deconectat sau server in curs de oprire
        } finally {
            clients.remove(socket);
        }
    }

    // REQUEST clientId depot destinatie tip greutate data
    // CONFIRM orderId
    private static String process(String message) {
        String[] m = message.split(" ");
        if (m[0].equals("CONFIRM")) {
            int id = Integer.parseInt(m[1]);
            return (service.confirm(id) ? "CONFIRMED " : "CONFIRM_FAILED ") + id;
        }
        Order o = service.reserve(Integer.parseInt(m[1]), Integer.parseInt(m[2]),
                Integer.parseInt(m[3]), Integer.parseInt(m[4]),
                Double.parseDouble(m[5]), LocalDate.parse(m[6]));
        if (o == null) return "REJECTED";
        return "RESERVED " + o.orderId + " " + service.transportValue(o);
    }

    private static void saveAudit(Path file) {
        String report = service.audit();   // lock-urile se elibereaza inainte de scriere
        try {
            Files.writeString(file, report + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.out.println("Nu pot scrie auditul: " + e.getMessage());
        }
    }
}

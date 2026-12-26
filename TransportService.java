import java.io.IOException;
import java.nio.file.*;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class TransportService {
    static final int DEPOTS = 3, TYPES = 3, DESTINATIONS = 4;
    static final double[] COST_PER_KM = {5.0, 7.0, 2.5};   // C(j)
    static final double[] MAX_LOAD = {24, 20, 3.5};        // G_max(j), tone
    static final int[][] DIST = {                          // Dist(i,X), km
            {100, 250, 400, 150},
            {200, 120, 300, 350},
            {450, 220, 180, 90}
    };
    static final int INITIAL_STOCK = 5;                    // U_initial(i,j)

    // Stocul unui depou pentru un tip de vehicul, plus comenzile lui
    private static class Stock {
        int available = INITIAL_STOCK;
        final List<Order> orders = new ArrayList<>();
    }

    private final Stock[][] stocks = new Stock[DEPOTS][TYPES];
    private final Map<Integer, Order> ordersById = new ConcurrentHashMap<>();
    private final Map<Integer, Order.Contract> contracts = new ConcurrentHashMap<>();
    private final Queue<Order.Cancellation> cancellations = new ConcurrentLinkedQueue<>();
    private final AtomicInteger orderIds = new AtomicInteger();
    private final AtomicInteger contractIds = new AtomicInteger();
    private final AtomicInteger cancellationIds = new AtomicInteger();
    private final ReadWriteLock auditLock = new ReentrantReadWriteLock();
    private final Duration signingTime;

    public TransportService(Duration signingTime) {
        this.signingTime = signingTime;
        // fisiere goale la fiecare pornire
        for (String file : new String[] {"trips.txt", "contracts.txt", "cancellations.txt"}) {
            try {
                Files.deleteIfExists(Path.of(file));
            } catch (IOException e) {
                System.out.println("Nu pot sterge " + file);
            }
        }
        for (int i = 0; i < DEPOTS; i++)
            for (int j = 0; j < TYPES; j++)
                stocks[i][j] = new Stock();
    }

    public double transportValue(Order o) {
        return DIST[o.depot][o.destination] * COST_PER_KM[o.vehicleType];
    }

    // Returneaza comanda, sau null daca cererea este respinsa
    public Order reserve(int clientId, int depot, int destination,
                         int type, double weight, LocalDate date) {
        Stock s = stocks[depot][type];
        synchronized (s) {
            if (s.available <= 0 || weight > MAX_LOAD[type]) return null;
            s.available--;
            Order o = new Order(orderIds.incrementAndGet(), clientId, depot,
                    destination, type, weight, date);
            s.orders.add(o);
            ordersById.put(o.orderId, o);
            saveTrip(o);
            return o;
        }
    }

    public boolean confirm(int orderId) {
        auditLock.readLock().lock();
        try {
            Order o = ordersById.get(orderId);
            if (o == null) return false;
            Stock s = stocks[o.depot][o.vehicleType];
            synchronized (s) {
                if (o.status != Order.Status.RESERVED) return false;
                if (isExpired(o)) {
                    cancel(o, s);
                    return false;
                }
                o.status = Order.Status.CONFIRMED;
                Order.Contract contract = new Order.Contract(contractIds.incrementAndGet(),
                        o.orderId, LocalDateTime.now(), transportValue(o));
                contracts.put(o.orderId, contract);
                save("contracts.txt", contract.toString());
                saveTrip(o);
                return true;
            }
        } finally {
            auditLock.readLock().unlock();
        }
    }

    private boolean isExpired(Order o) {
        return Duration.between(o.reservationTime, LocalDateTime.now())
                .compareTo(signingTime) > 0;
    }

    // Se apeleaza doar cand avem deja lock-ul pe s
    private void cancel(Order o, Stock s) {
        o.status = Order.Status.CANCELLED;
        s.available++;
        Order.Cancellation cancellation = new Order.Cancellation(
                cancellationIds.incrementAndGet(), o.orderId, LocalDateTime.now(), 0);
        cancellations.add(cancellation);
        save("cancellations.txt", cancellation.toString());
        saveTrip(o);
    }

    // O linie la fiecare schimbare de status; ultima linie a comenzii e cea actuala
    private void saveTrip(Order o) {
        save("trips.txt", "order_id=" + o.orderId + ", client_id=" + o.clientId
                + ", departure_depot=" + (o.depot + 1) + ", destination=" + (o.destination + 1)
                + ", vehicle_type=" + (o.vehicleType + 1) + ", cargo_weight=" + o.cargoWeight
                + ", transport_date=" + o.transportDate + ", status=" + o.status
                + ", reservation_time=" + o.reservationTime);
    }

    // synchronized: un singur thread scrie in fisiere la un moment dat
    private synchronized void save(String file, String line) {
        try {
            Files.writeString(Path.of(file), line + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.out.println("Nu pot scrie in " + file);
        }
    }

    public String audit() {
        auditLock.writeLock().lock();
        try {
            StringBuilder report = new StringBuilder("Audit: " + LocalDateTime.now() + "\n");
            List<Integer> unconfirmed = new ArrayList<>();

            for (int i = 0; i < DEPOTS; i++) {
                double revenue = 0;
                for (int j = 0; j < TYPES; j++) {
                    Stock s = stocks[i][j];
                    synchronized (s) {
                        int allocated = 0;
                        for (Order o : s.orders) {
                            if (o.status == Order.Status.RESERVED && isExpired(o)) cancel(o, s);

                            if (o.status == Order.Status.CANCELLED) continue;
                            allocated++;
                            if (o.status == Order.Status.RESERVED) unconfirmed.add(o.orderId);
                            else revenue += contracts.get(o.orderId).transportValue();
                        }
                        if (allocated > INITIAL_STOCK || s.available + allocated != INITIAL_STOCK)
                            report.append("EROARE stoc: depou ").append(i + 1)
                                    .append(", tip ").append(j + 1).append("\n");
                    }
                }
                report.append("Depou ").append(i + 1)
                        .append(", venit total: ").append(revenue).append("\n");
            }
            report.append("Comenzi neconfirmate: ").append(unconfirmed).append("\n");
            return report.toString();
        } finally {
            auditLock.writeLock().unlock();
        }
    }
}
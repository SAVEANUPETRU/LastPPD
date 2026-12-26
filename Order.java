import java.time.LocalDate;
import java.time.LocalDateTime;

public class Order {
    public enum Status { RESERVED, CONFIRMED, CANCELLED }

    public record Contract(int contractId, int orderId, LocalDateTime date, double transportValue) {}
    public record Cancellation(int cancellationId, int orderId, LocalDateTime date, double penaltyAmount) {}

    final int orderId;
    final int clientId;
    final int depot;
    final int destination;
    final int vehicleType;
    final double cargoWeight;
    final LocalDate transportDate;
    final LocalDateTime reservationTime = LocalDateTime.now();
    Status status = Status.RESERVED;

    public Order(int orderId, int clientId, int depot, int destination,
                 int vehicleType, double cargoWeight, LocalDate transportDate) {
        this.orderId = orderId;
        this.clientId = clientId;
        this.depot = depot;
        this.destination = destination;
        this.vehicleType = vehicleType;
        this.cargoWeight = cargoWeight;
        this.transportDate = transportDate;
    }
}

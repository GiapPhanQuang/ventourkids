import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.Instant;

public class TimeTest {
    public static void main(String[] args) {
        ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate desiredTourDate = LocalDate.of(2026, 8, 19);
        LocalTime timeOfDay = LocalTime.of(8, 0);
        Instant instant = desiredTourDate.atTime(timeOfDay).atZone(ZONE_VN).toInstant();
        System.out.println("Instant created: " + instant);
        System.out.println("Instant toString: " + instant.toString());
    }
}

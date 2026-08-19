import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

public class JacksonTest {
    public static void main(String[] args) throws Exception {
        ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate desiredTourDate = LocalDate.of(2026, 8, 19);
        LocalTime timeOfDay = LocalTime.of(8, 0);
        Instant instant = desiredTourDate.atTime(timeOfDay).atZone(ZONE_VN).toInstant();
        
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        // Default settings
        String json = mapper.writeValueAsString(instant);
        System.out.println("Serialized Instant: " + json);
        
        Instant deserialized = mapper.readValue(json, Instant.class);
        System.out.println("Deserialized Instant: " + deserialized);
    }
}

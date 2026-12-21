package ma.emsi.ebank.analyticsservice;

import org.springframework.web.bind.annotation.*;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
@RestController @RequestMapping("/api/stats")
public class StatsController {
    private final Map<String,String> stats=new ConcurrentHashMap<>();
    @KafkaListener(topics="bank-daily-stats",groupId="analytics-dashboard-${random.uuid}")
    public void update(org.apache.kafka.clients.consumer.ConsumerRecord<String,String> record) {
        stats.put(record.key(),record.value());
    }
    @GetMapping @PreAuthorize("hasRole('conseiller')")
    public Map<String,Object> get() {
        var result=new TreeMap<String,Object>();
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
        stats.forEach((key,value) -> {
            try { result.put(key,mapper.readValue(value,Map.class)); }
            catch(Exception e) { throw new IllegalStateException("Agrégat invalide",e); }
        });
        return result;
    }
}

package ma.emsi.ebank.analyticsservice;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.*;
import org.springframework.kafka.config.TopicBuilder;
@Configuration
public class KafkaTopics {
    @Bean NewTopic operationsTopic() { return TopicBuilder.name("bank-operations").partitions(1).replicas(1).build(); }
    @Bean NewTopic statsTopic() { return TopicBuilder.name("bank-daily-stats").partitions(1).replicas(1).build(); }
}

package ma.emsi.ebank.analyticsservice;

import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.*;
import org.apache.kafka.common.serialization.Serdes;
import org.springframework.context.annotation.*;
import java.time.*;
import java.util.*;
@Configuration
@org.springframework.kafka.annotation.EnableKafkaStreams
public class AnalyticsTopology {
    @Bean(name="defaultKafkaStreamsConfig")
    org.springframework.kafka.config.KafkaStreamsConfiguration streamsConfig(
            @org.springframework.beans.factory.annotation.Value("${spring.kafka.bootstrap-servers}") String bootstrap) {
        return new org.springframework.kafka.config.KafkaStreamsConfiguration(Map.of(
            org.apache.kafka.streams.StreamsConfig.APPLICATION_ID_CONFIG, "ebank-analytics",
            org.apache.kafka.streams.StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap,
            org.apache.kafka.clients.consumer.ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"));
    }
    public record Event(String id, String accountId, String type, double amount, String timestamp) {}
    public record Stats(long count, double debits, double credits) {
        Stats add(Event e) { return new Stats(count+1,debits+("DEBIT".equals(e.type())?e.amount():0),
            credits+("CREDIT".equals(e.type())?e.amount():0)); }
    }
    @Bean KStream<String,String> operations(StreamsBuilder builder) {
        var stream=builder.stream("bank-operations",Consumed.with(Serdes.String(),Serdes.String()));
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
        stream.mapValues(value -> {
            try { return mapper.readValue(value,Event.class); }
            catch (Exception e) { throw new IllegalArgumentException(e); }
        }).groupBy((key,e) -> e.accountId()+ "|" + Instant.parse(e.timestamp()).atZone(ZoneOffset.UTC).toLocalDate(),
            Grouped.with(Serdes.String(),new org.springframework.kafka.support.serializer.JsonSerde<>(Event.class).noTypeInfo()))
          .aggregate(() -> new Stats(0,0,0), (key,e,s) -> s.add(e),
            Materialized.with(Serdes.String(),new org.springframework.kafka.support.serializer.JsonSerde<>(Stats.class).noTypeInfo()))
          .toStream().mapValues(s -> {
              try { return mapper.writeValueAsString(s); } catch(Exception e) { throw new IllegalStateException(e); }
          }).to("bank-daily-stats",Produced.with(Serdes.String(),Serdes.String()));
        return stream;
    }
}

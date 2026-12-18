package dev.forkful.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
class KafkaConfig {
    /** Three partitions; events are keyed by order id, so each order stays ordered. */
    @Bean
    NewTopic orderEvents(ForkfulProperties props) {
        return TopicBuilder.name(props.kafka().orderEventsTopic()).partitions(3).replicas(1).build();
    }
}

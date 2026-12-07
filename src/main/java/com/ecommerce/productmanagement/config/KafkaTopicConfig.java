package com.ecommerce.productmanagement.config;

import com.ecommerce.productmanagement.event.KafkaTopics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Creates this service's topics on startup when {@code app.kafka.create-topics} is true.
 *
 * <p>Used for local development and tests only. In AWS the topics, partitions and ACLs are managed
 * by Terraform so that the application never needs admin rights on the cluster.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("app.kafka.create-topics")
public class KafkaTopicConfig {

    /**
     * The topic this service publishes to.
     *
     * @param properties application settings
     * @return the products topic definition
     */
    @Bean
    NewTopic productsTopic(AppProperties properties) {
        return TopicBuilder.name(KafkaTopics.PRODUCTS)
                .partitions(properties.kafka().partitions())
                .replicas(properties.kafka().replicationFactor())
                .build();
    }
}

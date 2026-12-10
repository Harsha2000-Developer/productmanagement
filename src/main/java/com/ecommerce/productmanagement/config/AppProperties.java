package com.ecommerce.productmanagement.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Application settings under the {@code app} prefix.
 *
 * <p>Bound once at startup and validated, so a missing or invalid value stops the service from
 * starting instead of failing later at runtime.
 *
 * @param kafka messaging settings
 * @param outbox transactional outbox relay settings
 */
@Validated
@ConfigurationProperties("app")
public record AppProperties(@Valid @NotNull Kafka kafka, @Valid @NotNull Outbox outbox) {

    /**
     * Kafka settings owned by this application (connection settings live under {@code spring.kafka}).
     *
     * @param source CloudEvents {@code source} attribute written on every published event
     * @param createTopics whether the service creates its topics on startup (local and test only;
     *     Terraform owns topics in cloud environments)
     * @param partitions partition count used when creating topics
     * @param replicationFactor replication factor used when creating topics
     */
    public record Kafka(
            @NotBlank String source,
            boolean createTopics,
            @Min(1) @Max(64) int partitions,
            @Min(1) @Max(5) short replicationFactor) {}

    /**
     * Outbox relay settings.
     *
     * @param pollInterval delay between relay runs
     * @param batchSize maximum messages published per run
     * @param sendTimeout how long to wait for a Kafka acknowledgement per message
     * @param retention how long published messages are kept before cleanup
     */
    public record Outbox(
            @NotNull Duration pollInterval,
            @Min(1) @Max(1000) int batchSize,
            @NotNull Duration sendTimeout,
            @NotNull Duration retention) {}
}

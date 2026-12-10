package com.ecommerce.productmanagement.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.productmanagement.event.KafkaTopics;
import com.ecommerce.productmanagement.event.outgoing.ProductEvents;
import com.ecommerce.productmanagement.repository.OutboxRepository;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the whole service against real Postgres and Kafka: HTTP, Flyway schema, JPA, transactional
 * outbox and delivery to Kafka. Skipped when Docker is not available.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class ProductApiIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private OutboxRepository outboxRepository;
    @Autowired
    private KafkaAdmin kafkaAdmin;
    @Autowired
    private JsonMapper json;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void productLifecyclePublishesSnapshotsWithIncreasingRevision() throws Exception {
        String body = mvc.perform(post("/api/v1/products").with(admin()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Desk Lamp\",\"price\":24.99,\"active\":true}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("ETag", "\"0\""))
                .andReturn().getResponse().getContentAsString();
        String id = json.readTree(body).get("id").asString();

        mvc.perform(get("/api/v1/products/" + id).with(customer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(24.99));

        // A stale ETag is rejected, the current one is accepted.
        mvc.perform(put("/api/v1/products/" + id).with(admin()).header("If-Match", "\"5\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Desk Lamp\",\"price\":19.99,\"active\":false}"))
                .andExpect(status().isPreconditionFailed());
        mvc.perform(put("/api/v1/products/" + id).with(admin()).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Desk Lamp\",\"price\":19.99,\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""));

        // Deactivated: hidden from customers, still visible to admins.
        mvc.perform(get("/api/v1/products/" + id).with(customer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/products/" + id).with(admin())).andExpect(status().isOk());

        await().atMost(Duration.ofSeconds(20)).until(() -> outboxRepository.countByPublishedAtIsNull() == 0);
        List<JsonNode> events = readEvents(id, 2);
        assertThat(events).extracting(event -> event.get("type").asString())
                .containsExactly(ProductEvents.CREATED, ProductEvents.UPDATED);
        assertThat(events.get(1).get("data").get("revision").asLong()).isEqualTo(1);
        assertThat(events.get(1).get("data").get("price").decimalValue()).isEqualByComparingTo("19.99");
        assertThat(events.get(1).get("data").get("active").asBoolean()).isFalse();
    }

    private List<JsonNode> readEvents(String key, int expected) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafkaAdmin.getConfigurationProperties().get("bootstrap.servers"),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        List<JsonNode> found = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer =
                     new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(KafkaTopics.PRODUCTS));
            await().atMost(Duration.ofSeconds(20)).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(record -> {
                    if (key.equals(record.key())) {
                        found.add(json.readTree(record.value()));
                    }
                });
                return found.size() >= expected;
            });
        }
        return found;
    }

    private static RequestPostProcessor customer() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}

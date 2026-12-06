package com.ecommerce.productmanagement.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ecommerce.productmanagement.domain.ProductDetails;
import com.ecommerce.productmanagement.domain.ProductEntity;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Mapping, Flyway schema and query tests against real Postgres. Carries over the repository tests
 * written for the original H2 version of this service.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(ProductRepositoryTest.Postgres.class)
@Testcontainers(disabledWithoutDocker = true)
class ProductRepositoryTest {

    @Autowired
    private ProductRepository repository;
    @Autowired
    private EntityManager entityManager;

    @Test
    void persistsFieldsWithExactPriceScaleAndVersion() {
        UUID id = repository.saveAndFlush(product("Pen", "1.50", true)).getId();
        entityManager.clear();

        ProductEntity found = repository.findById(id).orElseThrow();
        assertThat(found.getName()).isEqualTo("Pen");
        assertThat(found.getPrice()).isEqualTo(new BigDecimal("1.50"));
        assertThat(found.getVersion()).isZero();
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    void storesLargestAllowedPrice() {
        BigDecimal max = new BigDecimal("9999999999.99");
        UUID id = repository.saveAndFlush(product("Yacht", max.toPlainString(), false)).getId();
        entityManager.clear();

        assertThat(repository.findById(id).orElseThrow().getPrice()).isEqualByComparingTo(max);
    }

    @Test
    void updateIncrementsVersion() {
        ProductEntity product = repository.saveAndFlush(product("Mug", "7.00", true));
        product.apply(new ProductDetails("Travel Mug", null, new BigDecimal("12.25"), false));
        repository.saveAndFlush(product);
        entityManager.clear();

        ProductEntity reloaded = repository.findById(product.getId()).orElseThrow();
        assertThat(reloaded.getName()).isEqualTo("Travel Mug");
        assertThat(reloaded.isActive()).isFalse();
        assertThat(reloaded.getVersion()).isEqualTo(1L);
    }

    @Test
    void searchesActiveProductsByNameIgnoringCase() {
        repository.saveAndFlush(product("Desk LAMP", "20.00", true));
        repository.saveAndFlush(product("Floor lamp", "40.00", false));
        repository.saveAndFlush(product("Chair", "80.00", true));

        var page = PageRequest.of(0, 10);
        assertThat(repository.findByActiveTrueAndNameContainingIgnoreCase("lamp", page))
                .extracting(ProductEntity::getName).containsExactly("Desk LAMP");
        assertThat(repository.findByNameContainingIgnoreCase("lamp", page)).hasSize(2);
        assertThat(repository.findByActiveTrue(page)).extracting(ProductEntity::getName)
                .containsExactlyInAnyOrder("Desk LAMP", "Chair");
    }

    @Test
    void databaseRejectsNameLongerThanColumn() {
        assertThatThrownBy(() -> repository.saveAndFlush(product("x".repeat(161), "1.00", true)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsNonPositivePrice() {
        assertThatThrownBy(() -> repository.saveAndFlush(product("Free", "0.00", true)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static ProductEntity product(String name, String price, boolean active) {
        return new ProductEntity(new ProductDetails(name, null, new BigDecimal(price), active));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Postgres {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"));
        }
    }
}

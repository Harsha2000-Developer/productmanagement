package com.ecommerce.productmanagement.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ecommerce.productmanagement.model.Product;
import com.ecommerce.productmanagement.model.ProductDetails;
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
    private ProductRepository productRepository;
    @Autowired
    private EntityManager entityManager;

    @Test
    void persistsFieldsWithExactPriceScaleAndVersion() {
        UUID id = productRepository.saveAndFlush(product("Pen", "1.50", true)).getId();
        entityManager.clear();

        Product found = productRepository.findById(id).orElseThrow();
        assertThat(found.getName()).isEqualTo("Pen");
        assertThat(found.getPrice()).isEqualTo(new BigDecimal("1.50"));
        assertThat(found.getVersion()).isZero();
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    void storesLargestAllowedPrice() {
        BigDecimal max = new BigDecimal("9999999999.99");
        UUID id = productRepository.saveAndFlush(product("Yacht", max.toPlainString(), false)).getId();
        entityManager.clear();

        assertThat(productRepository.findById(id).orElseThrow().getPrice()).isEqualByComparingTo(max);
    }

    @Test
    void updateIncrementsVersion() {
        Product product = productRepository.saveAndFlush(product("Mug", "7.00", true));
        product.apply(new ProductDetails("Travel Mug", null, new BigDecimal("12.25"), false));
        productRepository.saveAndFlush(product);
        entityManager.clear();

        Product reloaded = productRepository.findById(product.getId()).orElseThrow();
        assertThat(reloaded.getName()).isEqualTo("Travel Mug");
        assertThat(reloaded.isActive()).isFalse();
        assertThat(reloaded.getVersion()).isEqualTo(1L);
    }

    @Test
    void searchesActiveProductsByNameIgnoringCase() {
        productRepository.saveAndFlush(product("Desk LAMP", "20.00", true));
        productRepository.saveAndFlush(product("Floor lamp", "40.00", false));
        productRepository.saveAndFlush(product("Chair", "80.00", true));

        var page = PageRequest.of(0, 10);
        assertThat(productRepository.findByActiveTrueAndNameContainingIgnoreCase("lamp", page))
                .extracting(Product::getName).containsExactly("Desk LAMP");
        assertThat(productRepository.findByNameContainingIgnoreCase("lamp", page)).hasSize(2);
        assertThat(productRepository.findByActiveTrue(page)).extracting(Product::getName)
                .containsExactlyInAnyOrder("Desk LAMP", "Chair");
    }

    @Test
    void databaseRejectsNameLongerThanColumn() {
        assertThatThrownBy(() -> productRepository.saveAndFlush(product("x".repeat(161), "1.00", true)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsNonPositivePrice() {
        assertThatThrownBy(() -> productRepository.saveAndFlush(product("Free", "0.00", true)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static Product product(String name, String price, boolean active) {
        return new Product(new ProductDetails(name, null, new BigDecimal(price), active));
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

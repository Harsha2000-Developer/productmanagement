package com.ecommerce.productmanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persistence tests for ProductRepository and the ProductEntity mapping against H2.
 * Each test runs in a transaction that is rolled back afterwards.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:productrepository;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password="
})
@Transactional
class ProductRepositoryTests {

    @Autowired
    private ProductRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void saveGeneratesUuidAndPersistsFields() {
        ProductEntity saved = repository.save(new ProductEntity("Notebook", new BigDecimal("3.49"), true));
        flushAndClear();

        assertThat(saved.id()).isNotNull();
        ProductEntity found = repository.findById(saved.id()).orElseThrow();
        assertThat(found.name()).isEqualTo("Notebook");
        assertThat(found.price()).isEqualByComparingTo("3.49");
        assertThat(found.active()).isTrue();
    }

    @Test
    void priceKeepsTwoDecimalPlaces() {
        UUID id = repository.save(new ProductEntity("Pen", new BigDecimal("1.50"), true)).id();
        flushAndClear();

        assertThat(repository.findById(id).orElseThrow().price()).isEqualTo(new BigDecimal("1.50"));
    }

    @Test
    void storesLargestAllowedPrice() {
        BigDecimal max = new BigDecimal("9999999999.99");
        UUID id = repository.save(new ProductEntity("Yacht", max, false)).id();
        flushAndClear();

        assertThat(repository.findById(id).orElseThrow().price()).isEqualByComparingTo(max);
    }

    @Test
    void findByIdReturnsEmptyForUnknownId() {
        assertThat(repository.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void updatePersistsChanges() {
        ProductEntity entity = repository.save(new ProductEntity("Mug", new BigDecimal("7.00"), true));
        flushAndClear();

        ProductEntity loaded = repository.findById(entity.id()).orElseThrow();
        loaded.update("Travel Mug", new BigDecimal("12.25"), false);
        repository.save(loaded);
        flushAndClear();

        ProductEntity reloaded = repository.findById(entity.id()).orElseThrow();
        assertThat(reloaded.name()).isEqualTo("Travel Mug");
        assertThat(reloaded.price()).isEqualByComparingTo("12.25");
        assertThat(reloaded.active()).isFalse();
    }

    @Test
    void findAllSortedByIdReturnsProductsInIdOrder() {
        repository.save(new ProductEntity("A", new BigDecimal("1.00"), true));
        repository.save(new ProductEntity("B", new BigDecimal("2.00"), true));
        repository.save(new ProductEntity("C", new BigDecimal("3.00"), true));
        flushAndClear();

        List<UUID> ids = repository.findAll(Sort.by("id")).stream().map(ProductEntity::id).toList();
        assertThat(ids).hasSize(3).isSortedAccordingTo(UUID::compareTo);
    }

    @Test
    void rejectsNullName() {
        assertThatThrownBy(() -> repository.saveAndFlush(new ProductEntity(null, new BigDecimal("1.00"), true)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsNullPrice() {
        assertThatThrownBy(() -> repository.saveAndFlush(new ProductEntity("No price", null, true)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsNameLongerThanColumnLength() {
        assertThatThrownBy(() -> repository.saveAndFlush(
                new ProductEntity("x".repeat(161), new BigDecimal("1.00"), true)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}

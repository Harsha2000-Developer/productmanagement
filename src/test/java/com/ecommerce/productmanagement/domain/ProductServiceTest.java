package com.ecommerce.productmanagement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.productmanagement.events.OutboxWriter;
import com.ecommerce.productmanagement.events.ProductEvents;
import com.ecommerce.productmanagement.events.Topics;
import com.ecommerce.productmanagement.persistence.ProductRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    private static final PageRequest PAGE = PageRequest.of(0, 20);

    @Mock
    private ProductRepository products;
    @Mock
    private OutboxWriter outbox;
    @InjectMocks
    private ProductService service;

    @Test
    void createTrimsFieldsSavesAndPublishesSnapshot() {
        when(products.saveAndFlush(any())).thenAnswer(call -> withVersion(call.getArgument(0), 0L));

        ProductEntity product = service.create(new ProductDetails("  Desk Lamp ", "  ", new BigDecimal("24.99"), true));

        assertThat(product.getName()).isEqualTo("Desk Lamp");
        assertThat(product.getDescription()).isNull();
        verify(outbox).append(Topics.PRODUCTS, product.getId().toString(), ProductEvents.CREATED,
                new ProductEvents.ProductSnapshot(product.getId(), "Desk Lamp", new BigDecimal("24.99"), true, 0));
    }

    @Test
    void listChoosesQueryByVisibilityAndSearch() {
        PageImpl<ProductEntity> empty = new PageImpl<>(List.of(), PAGE, 0);
        when(products.findByActiveTrue(PAGE)).thenReturn(empty);
        when(products.findByActiveTrueAndNameContainingIgnoreCase("lamp", PAGE)).thenReturn(empty);
        when(products.findAll(PAGE)).thenReturn(empty);
        when(products.findByNameContainingIgnoreCase("lamp", PAGE)).thenReturn(empty);

        service.list(null, false, PAGE);
        service.list(" lamp ", false, PAGE);
        service.list("  ", true, PAGE);
        service.list("lamp", true, PAGE);

        verify(products).findByActiveTrue(PAGE);
        verify(products).findByActiveTrueAndNameContainingIgnoreCase("lamp", PAGE);
        verify(products).findAll(PAGE);
        verify(products).findByNameContainingIgnoreCase("lamp", PAGE);
    }

    @Test
    void getHidesInactiveProductsFromCustomers() {
        ProductEntity inactive = product(false, 2L);
        when(products.findById(inactive.getId())).thenReturn(Optional.of(inactive));

        assertThat(service.get(inactive.getId(), true)).isSameAs(inactive);
        assertThatThrownBy(() -> service.get(inactive.getId(), false))
                .isInstanceOf(NotFoundException.class)
                .extracting("code").isEqualTo("PRODUCT_NOT_FOUND");
    }

    @Test
    void updateAppliesChangesAndPublishesNewRevision() {
        ProductEntity existing = product(true, 1L);
        when(products.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(products.saveAndFlush(existing)).thenAnswer(call -> withVersion(existing, 2L));

        ProductEntity updated = service.update(existing.getId(),
                new ProductDetails("Lamp v2", "Brighter", new BigDecimal("29.00"), false), 1L);

        assertThat(updated.getName()).isEqualTo("Lamp v2");
        assertThat(updated.isActive()).isFalse();
        verify(outbox).append(eq(Topics.PRODUCTS), eq(existing.getId().toString()), eq(ProductEvents.UPDATED),
                eq(new ProductEvents.ProductSnapshot(existing.getId(), "Lamp v2", new BigDecimal("29.00"), false, 2)));
    }

    @Test
    void updateWithStaleVersionIsRejectedWithoutChanges() {
        ProductEntity existing = product(true, 3L);
        when(products.findById(existing.getId())).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.update(existing.getId(),
                new ProductDetails("New", null, BigDecimal.TEN, true), 2L))
                .isInstanceOf(PreconditionFailedException.class)
                .extracting("code").isEqualTo("PRODUCT_VERSION_MISMATCH");
        assertThat(existing.getName()).isEqualTo("Lamp");
        verify(outbox, never()).append(anyString(), anyString(), anyString(), any());
    }

    @Test
    void updateOfUnknownProductIs404() {
        UUID id = UUID.randomUUID();
        when(products.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(id, new ProductDetails("X", null, BigDecimal.ONE, true), null))
                .isInstanceOf(NotFoundException.class);
    }

    private static ProductEntity product(boolean active, long version) {
        return withVersion(new ProductEntity(new ProductDetails("Lamp", null, new BigDecimal("24.99"), active)), version);
    }

    private static ProductEntity withVersion(ProductEntity product, long version) {
        ReflectionTestUtils.setField(product, "version", version);
        return product;
    }
}

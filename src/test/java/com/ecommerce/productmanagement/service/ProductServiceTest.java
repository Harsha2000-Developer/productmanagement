package com.ecommerce.productmanagement.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.productmanagement.event.KafkaTopics;
import com.ecommerce.productmanagement.event.outgoing.EventPublisher;
import com.ecommerce.productmanagement.event.outgoing.ProductEvents;
import com.ecommerce.productmanagement.exception.NotFoundException;
import com.ecommerce.productmanagement.exception.PreconditionFailedException;
import com.ecommerce.productmanagement.model.Product;
import com.ecommerce.productmanagement.model.ProductDetails;
import com.ecommerce.productmanagement.repository.ProductRepository;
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
    private ProductRepository productRepository;
    @Mock
    private EventPublisher eventPublisher;
    @InjectMocks
    private ProductService productService;

    @Test
    void createTrimsFieldsSavesAndPublishesSnapshot() {
        when(productRepository.saveAndFlush(any())).thenAnswer(call -> withVersion(call.getArgument(0), 0L));

        Product product = productService.createProduct(new ProductDetails("  Desk Lamp ", "  ", new BigDecimal("24.99"), true));

        assertThat(product.getName()).isEqualTo("Desk Lamp");
        assertThat(product.getDescription()).isNull();
        verify(eventPublisher).publish(KafkaTopics.PRODUCTS, product.getId().toString(), ProductEvents.CREATED,
                new ProductEvents.ProductSnapshot(product.getId(), "Desk Lamp", new BigDecimal("24.99"), true, 0));
    }

    @Test
    void listChoosesQueryByVisibilityAndSearch() {
        PageImpl<Product> empty = new PageImpl<>(List.of(), PAGE, 0);
        when(productRepository.findByActiveTrue(PAGE)).thenReturn(empty);
        when(productRepository.findByActiveTrueAndNameContainingIgnoreCase("lamp", PAGE)).thenReturn(empty);
        when(productRepository.findAll(PAGE)).thenReturn(empty);
        when(productRepository.findByNameContainingIgnoreCase("lamp", PAGE)).thenReturn(empty);

        productService.listProducts(null, false, PAGE);
        productService.listProducts(" lamp ", false, PAGE);
        productService.listProducts("  ", true, PAGE);
        productService.listProducts("lamp", true, PAGE);

        verify(productRepository).findByActiveTrue(PAGE);
        verify(productRepository).findByActiveTrueAndNameContainingIgnoreCase("lamp", PAGE);
        verify(productRepository).findAll(PAGE);
        verify(productRepository).findByNameContainingIgnoreCase("lamp", PAGE);
    }

    @Test
    void getHidesInactiveProductsFromCustomers() {
        Product inactive = product(false, 2L);
        when(productRepository.findById(inactive.getId())).thenReturn(Optional.of(inactive));

        assertThat(productService.getProduct(inactive.getId(), true)).isSameAs(inactive);
        assertThatThrownBy(() -> productService.getProduct(inactive.getId(), false))
                .isInstanceOf(NotFoundException.class)
                .extracting("code").isEqualTo("PRODUCT_NOT_FOUND");
    }

    @Test
    void updateAppliesChangesAndPublishesNewRevision() {
        Product existing = product(true, 1L);
        when(productRepository.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(productRepository.saveAndFlush(existing)).thenAnswer(call -> withVersion(existing, 2L));

        Product updated = productService.updateProduct(existing.getId(),
                new ProductDetails("Lamp v2", "Brighter", new BigDecimal("29.00"), false), 1L);

        assertThat(updated.getName()).isEqualTo("Lamp v2");
        assertThat(updated.isActive()).isFalse();
        verify(eventPublisher).publish(eq(KafkaTopics.PRODUCTS), eq(existing.getId().toString()), eq(ProductEvents.UPDATED),
                eq(new ProductEvents.ProductSnapshot(existing.getId(), "Lamp v2", new BigDecimal("29.00"), false, 2)));
    }

    @Test
    void updateWithStaleVersionIsRejectedWithoutChanges() {
        Product existing = product(true, 3L);
        when(productRepository.findById(existing.getId())).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> productService.updateProduct(existing.getId(),
                new ProductDetails("New", null, BigDecimal.TEN, true), 2L))
                .isInstanceOf(PreconditionFailedException.class)
                .extracting("code").isEqualTo("PRODUCT_VERSION_MISMATCH");
        assertThat(existing.getName()).isEqualTo("Lamp");
        verify(eventPublisher, never()).publish(anyString(), anyString(), anyString(), any());
    }

    @Test
    void updateOfUnknownProductIs404() {
        UUID id = UUID.randomUUID();
        when(productRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.updateProduct(id, new ProductDetails("X", null, BigDecimal.ONE, true), null))
                .isInstanceOf(NotFoundException.class);
    }

    private static Product product(boolean active, long version) {
        return withVersion(new Product(new ProductDetails("Lamp", null, new BigDecimal("24.99"), active)), version);
    }

    private static Product withVersion(Product product, long version) {
        ReflectionTestUtils.setField(product, "version", version);
        return product;
    }
}

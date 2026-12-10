package com.ecommerce.productmanagement.service;

import com.ecommerce.productmanagement.event.KafkaTopics;
import com.ecommerce.productmanagement.event.outgoing.EventPublisher;
import com.ecommerce.productmanagement.event.outgoing.ProductEvents;
import com.ecommerce.productmanagement.exception.NotFoundException;
import com.ecommerce.productmanagement.exception.PreconditionFailedException;
import com.ecommerce.productmanagement.model.Product;
import com.ecommerce.productmanagement.model.ProductDetails;
import com.ecommerce.productmanagement.repository.ProductRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business rules for the product catalog.
 *
 * <p>Every change is saved together with a full snapshot event in one transaction (transactional
 * outbox). The snapshot's {@code revision} lets consumers ignore events that arrive late.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final EventPublisher eventPublisher;

    /**
     * Adds a product to the catalog.
     *
     * @param details product fields
     * @return the saved product
     */
    @Transactional
    public Product createProduct(ProductDetails details) {
        Product saved = productRepository.saveAndFlush(new Product(details));
        publishProductEvent(ProductEvents.CREATED, saved);
        log.info("Created product {} '{}' at price {}", saved.getId(), saved.getName(), saved.getPrice());
        return saved;
    }

    /**
     * Lists products, one page at a time.
     *
     * @param query optional case-insensitive part of the name
     * @param includeInactive whether to include deactivated products (admins only)
     * @param page page request
     * @return the requested page
     */
    @Transactional(readOnly = true)
    public Page<Product> listProducts(String query, boolean includeInactive, Pageable page) {
        log.debug("Listing products: search='{}', includeInactive={}, page={}", query, includeInactive, page);
        boolean search = query != null && !query.isBlank();
        if (includeInactive) {
            return search ? productRepository.findByNameContainingIgnoreCase(query.strip(), page)
                    : productRepository.findAll(page);
        }
        return search
                ? productRepository.findByActiveTrueAndNameContainingIgnoreCase(query.strip(), page)
                : productRepository.findByActiveTrue(page);
    }

    /**
     * Finds one product.
     *
     * @param id product ID
     * @param includeInactive whether a deactivated product may be returned
     * @return the product
     * @throws NotFoundException if there is no such product, or it is inactive and not included
     */
    @Transactional(readOnly = true)
    public Product getProduct(UUID id, boolean includeInactive) {
        return productRepository.findById(id)
                .filter(product -> includeInactive || product.isActive())
                .orElseThrow(() -> {
                    log.debug("Product {} not found (includeInactive={})", id, includeInactive);
                    return new NotFoundException("PRODUCT_NOT_FOUND", "Product not found");
                });
    }

    /**
     * Replaces a product's fields.
     *
     * @param id product ID
     * @param details new fields
     * @param expectedVersion the version the client last read ({@code If-Match}), or {@code null}
     *     to skip the check
     * @return the updated product
     * @throws NotFoundException if there is no such product
     * @throws PreconditionFailedException if the product changed since the client read it
     */
    @Transactional
    public Product updateProduct(UUID id, ProductDetails details, Long expectedVersion) {
        Product product = getProduct(id, true);
        if (expectedVersion != null && !expectedVersion.equals(product.getVersion())) {
            log.warn("Update of product {} rejected: client had version {}, current version is {}",
                    id, expectedVersion, product.getVersion());
            throw new PreconditionFailedException("PRODUCT_VERSION_MISMATCH",
                    "The product was changed by another request. Read it again and retry.");
        }
        product.apply(details);
        Product saved = productRepository.saveAndFlush(product);
        publishProductEvent(ProductEvents.UPDATED, saved);
        log.info("Updated product {} (now version {}, active={})", saved.getId(), saved.getVersion(), saved.isActive());
        return saved;
    }

    /** Queues a full copy of the product as an event, so other services can keep their copy up to date. */
    private void publishProductEvent(String type, Product product) {
        eventPublisher.publish(KafkaTopics.PRODUCTS, product.getId().toString(), type, ProductEvents.snapshot(product));
    }
}

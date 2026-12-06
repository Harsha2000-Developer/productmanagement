package com.ecommerce.productmanagement.domain;

import com.ecommerce.productmanagement.events.OutboxWriter;
import com.ecommerce.productmanagement.events.ProductEvents;
import com.ecommerce.productmanagement.events.Topics;
import com.ecommerce.productmanagement.persistence.ProductRepository;
import java.util.UUID;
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
@Service
public class ProductService {

    private final ProductRepository products;
    private final OutboxWriter outbox;

    /**
     * Creates the service.
     *
     * @param products product repository
     * @param outbox writes events in the caller's transaction
     */
    public ProductService(ProductRepository products, OutboxWriter outbox) {
        this.products = products;
        this.outbox = outbox;
    }

    /**
     * Adds a product to the catalog.
     *
     * @param details product fields
     * @return the saved product
     */
    @Transactional
    public ProductEntity create(ProductDetails details) {
        ProductEntity saved = products.saveAndFlush(new ProductEntity(details));
        publish(ProductEvents.CREATED, saved);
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
    public Page<ProductEntity> list(String query, boolean includeInactive, Pageable page) {
        boolean search = query != null && !query.isBlank();
        if (includeInactive) {
            return search ? products.findByNameContainingIgnoreCase(query.strip(), page) : products.findAll(page);
        }
        return search
                ? products.findByActiveTrueAndNameContainingIgnoreCase(query.strip(), page)
                : products.findByActiveTrue(page);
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
    public ProductEntity get(UUID id, boolean includeInactive) {
        return products.findById(id)
                .filter(product -> includeInactive || product.isActive())
                .orElseThrow(() -> new NotFoundException("PRODUCT_NOT_FOUND", "Product not found"));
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
    public ProductEntity update(UUID id, ProductDetails details, Long expectedVersion) {
        ProductEntity product = get(id, true);
        if (expectedVersion != null && !expectedVersion.equals(product.getVersion())) {
            throw new PreconditionFailedException("PRODUCT_VERSION_MISMATCH",
                    "The product was changed by another request. Read it again and retry.");
        }
        product.apply(details);
        ProductEntity saved = products.saveAndFlush(product);
        publish(ProductEvents.UPDATED, saved);
        return saved;
    }

    private void publish(String type, ProductEntity product) {
        outbox.append(Topics.PRODUCTS, product.getId().toString(), type, ProductEvents.snapshot(product));
    }
}

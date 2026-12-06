package com.ecommerce.productmanagement.events;

import com.ecommerce.productmanagement.domain.ProductEntity;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Payloads published on {@code products.v1}.
 *
 * <p>Both event types carry a full snapshot, so a consumer can rebuild its copy from any single
 * event. {@code revision} increases with every change; consumers keep the highest one they have
 * seen and ignore older snapshots.
 */
public final class ProductEvents {

    /** Event type: a product was added. */
    public static final String CREATED = "com.ecommerce.products.ProductCreated";
    /** Event type: a product's name, price or active flag changed. */
    public static final String UPDATED = "com.ecommerce.products.ProductUpdated";

    private ProductEvents() {}

    /**
     * Builds the snapshot for a saved product.
     *
     * @param product the product, after flush so its version is current
     * @return the event payload
     */
    public static ProductSnapshot snapshot(ProductEntity product) {
        return new ProductSnapshot(product.getId(), product.getName(), product.getPrice(), product.isActive(),
                product.getVersion());
    }

    /**
     * The state of a product after a change.
     *
     * @param productId product ID
     * @param name display name
     * @param price unit price in USD
     * @param active whether it is on sale
     * @param revision increases with every change
     */
    public record ProductSnapshot(UUID productId, String name, BigDecimal price, boolean active, long revision) {}
}

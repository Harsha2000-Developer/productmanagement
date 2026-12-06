package com.ecommerce.productmanagement.api;

import com.ecommerce.productmanagement.domain.ProductEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A product as returned by the API.
 *
 * @param id product ID
 * @param name display name
 * @param description description, or {@code null}
 * @param price unit price in USD
 * @param active whether it is on sale
 * @param version changes with every update; send it back in {@code If-Match}
 * @param createdAt creation time
 * @param updatedAt last change time
 */
@Schema(name = "Product")
public record ProductResponse(UUID id, String name, String description, BigDecimal price, boolean active,
        long version, Instant createdAt, Instant updatedAt) {

    /**
     * Maps an entity to its API form.
     *
     * @param product the entity
     * @return the response body
     */
    public static ProductResponse from(ProductEntity product) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(), product.getPrice(),
                product.isActive(), product.getVersion(), product.getCreatedAt(), product.getUpdatedAt());
    }
}

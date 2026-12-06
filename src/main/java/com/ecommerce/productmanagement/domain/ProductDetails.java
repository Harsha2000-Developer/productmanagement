package com.ecommerce.productmanagement.domain;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * The editable fields of a product, already validated by the API layer.
 *
 * @param name display name
 * @param description optional description
 * @param price unit price in USD, two decimal places
 * @param active whether the product is on sale
 */
public record ProductDetails(String name, String description, BigDecimal price, boolean active) {

    /** Trims text fields and turns a blank description into none. */
    public ProductDetails {
        name = Objects.requireNonNull(name).strip();
        description = description == null || description.isBlank() ? null : description.strip();
        price = Objects.requireNonNull(price);
    }
}

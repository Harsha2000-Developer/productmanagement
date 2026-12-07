package com.ecommerce.productmanagement.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A product in the catalog. Prices are in US dollars with two decimal places.
 *
 * <p>Products are never deleted, because orders refer to them; they are deactivated instead, which
 * hides them from customers and stops new purchases.
 */
@Entity
@Table(name = "products")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product {

    @Id
    private UUID id;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(nullable = false)
    private boolean active;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Creates a product with a new random ID.
     *
     * @param details name, description, price and active flag
     */
    public Product(ProductDetails details) {
        this.id = UUID.randomUUID();
        apply(details);
    }

    /**
     * Replaces the editable fields.
     *
     * @param details new values
     */
    public void apply(ProductDetails details) {
        Objects.requireNonNull(details);
        this.name = details.name();
        this.description = details.description();
        this.price = details.price();
        this.active = details.active();
    }
}

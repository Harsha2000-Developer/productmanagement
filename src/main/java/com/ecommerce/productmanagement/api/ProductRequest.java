package com.ecommerce.productmanagement.api;

import com.ecommerce.productmanagement.domain.ProductDetails;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Body for creating or replacing a product.
 *
 * @param name display name, 1 to 160 characters after trimming
 * @param description optional description, up to 2000 characters
 * @param price unit price in USD, at least 0.01, at most two decimals
 * @param active whether customers can see and buy it
 */
@Schema(name = "ProductRequest")
public record ProductRequest(
        @Schema(example = "Desk Lamp") @NotBlank @Size(max = 160) String name,
        @Schema(example = "LED lamp with a flexible arm") @Size(max = 2000) String description,
        @Schema(example = "24.99") @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal price,
        @Schema(example = "true") @NotNull Boolean active) {

    /**
     * Converts to the domain form.
     *
     * @return the product details
     */
    public ProductDetails toDetails() {
        return new ProductDetails(name, description, price, active);
    }
}

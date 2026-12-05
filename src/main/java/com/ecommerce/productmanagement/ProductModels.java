package com.ecommerce.productmanagement;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

final class ProductModels {
    private ProductModels() {}

    record ProductInput(@NotBlank @Size(max = 160) String name,
                        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal price,
                        @NotNull Boolean active) {}
    record Product(UUID id, String name, BigDecimal price, boolean active) {}
}

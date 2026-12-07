package com.ecommerce.productmanagement.controller;

import com.ecommerce.productmanagement.dto.PageResponse;
import com.ecommerce.productmanagement.dto.ProductRequest;
import com.ecommerce.productmanagement.dto.ProductResponse;
import com.ecommerce.productmanagement.model.Product;
import com.ecommerce.productmanagement.security.Roles;
import com.ecommerce.productmanagement.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Product catalog endpoints.
 *
 * <p>Any signed-in user can browse active products. Only {@code admin} can create and change
 * products and see deactivated ones. Responses for single products carry an {@code ETag}; sending
 * it back in {@code If-Match} on update prevents overwriting someone else's change.
 */
@RestController
@RequestMapping(ApiPaths.PRODUCTS)
@Validated
@Tag(name = "Products", description = "Product catalog")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    /**
     * Adds a product. Admin only.
     *
     * @param request product fields
     * @return 201 with the product, its location and ETag
     */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a product (admin)")
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        Product product = productService.createProduct(request.toDetails());
        return ResponseEntity.created(URI.create(ApiPaths.PRODUCTS + "/" + product.getId()))
                .eTag(ETags.of(product.getVersion()))
                .body(ProductResponse.from(product));
    }

    /**
     * Lists products. Customers see active products; admins can include inactive ones.
     *
     * @param q optional part of the name to search for
     * @param includeInactive admins only: also return deactivated products
     * @param page zero-based page number
     * @param size page size, 1 to 100
     * @param caller the authenticated caller
     * @return one page of products, newest first
     */
    @GetMapping
    @Operation(summary = "List products")
    public PageResponse<ProductResponse> list(
            @RequestParam(required = false) @Size(max = 100) String q,
            @Parameter(description = "Admins only") @RequestParam(defaultValue = "false") boolean includeInactive,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            Authentication caller) {
        var request = PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        boolean inactive = includeInactive && Roles.isAdmin(caller);
        return PageResponse.of(productService.listProducts(q, inactive, request), ProductResponse::from);
    }

    /**
     * Returns one product. Deactivated products are visible to admins only.
     *
     * @param id product ID
     * @param caller the authenticated caller
     * @return the product with its ETag
     */
    @GetMapping("/{id}")
    @Operation(summary = "Get a product")
    public ResponseEntity<ProductResponse> get(@PathVariable UUID id, Authentication caller) {
        Product product = productService.getProduct(id, Roles.isAdmin(caller));
        return ResponseEntity.ok().eTag(ETags.of(product.getVersion())).body(ProductResponse.from(product));
    }

    /**
     * Replaces a product's fields. Admin only. Set {@code active} to false to deactivate it.
     *
     * @param id product ID
     * @param ifMatch optional ETag from a previous read
     * @param request new fields
     * @return the updated product with its new ETag
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a product (admin)")
    public ResponseEntity<ProductResponse> update(@PathVariable UUID id,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody ProductRequest request) {
        Product product = productService.updateProduct(id, request.toDetails(), ETags.parse(ifMatch));
        return ResponseEntity.ok().eTag(ETags.of(product.getVersion())).body(ProductResponse.from(product));
    }
}

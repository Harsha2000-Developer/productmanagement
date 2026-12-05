package com.ecommerce.productmanagement;

import com.ecommerce.productmanagement.ProductModels.Product;
import com.ecommerce.productmanagement.ProductModels.ProductInput;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/products")
class ProductController {
    private final ProductService service;

    ProductController(ProductService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Product create(@Valid @RequestBody ProductInput input) {
        return service.create(input);
    }

    @GetMapping
    List<Product> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    Product get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PutMapping("/{id}")
    Product update(@PathVariable UUID id, @Valid @RequestBody ProductInput input) {
        return service.update(id, input);
    }
}

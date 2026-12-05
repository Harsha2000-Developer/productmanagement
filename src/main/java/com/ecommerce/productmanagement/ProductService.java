package com.ecommerce.productmanagement;

import com.ecommerce.productmanagement.ProductModels.Product;
import com.ecommerce.productmanagement.ProductModels.ProductInput;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class ProductService {
    private final ProductRepository repository;

    ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    @Transactional
    Product create(ProductInput input) {
        return save(new ProductEntity(input.name().strip(), input.price(), input.active()));
    }

    @Transactional(readOnly = true)
    List<Product> list() {
        return repository.findAll(Sort.by("id")).stream().map(ProductService::view).toList();
    }

    @Transactional(readOnly = true)
    Product get(UUID id) {
        return view(require(id));
    }

    @Transactional
    Product update(UUID id, ProductInput input) {
        ProductEntity entity = require(id);
        entity.update(input.name().strip(), input.price(), input.active());
        return save(entity);
    }

    private ProductEntity require(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
    }

    private Product save(ProductEntity entity) {
        return view(repository.save(entity));
    }

    private static Product view(ProductEntity entity) {
        return new Product(entity.id(), entity.name(), entity.price(), entity.active());
    }
}

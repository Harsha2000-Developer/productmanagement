package com.ecommerce.productmanagement.repository;

import com.ecommerce.productmanagement.model.Product;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Product persistence. */
public interface ProductRepository extends JpaRepository<Product, UUID> {

    /**
     * Active products only.
     *
     * @param page page request
     * @return one page
     */
    Page<Product> findByActiveTrue(Pageable page);

    /**
     * Active products whose name contains the text, ignoring case.
     *
     * @param name text to find
     * @param page page request
     * @return one page
     */
    Page<Product> findByActiveTrueAndNameContainingIgnoreCase(String name, Pageable page);

    /**
     * All products whose name contains the text, ignoring case.
     *
     * @param name text to find
     * @param page page request
     * @return one page
     */
    Page<Product> findByNameContainingIgnoreCase(String name, Pageable page);
}

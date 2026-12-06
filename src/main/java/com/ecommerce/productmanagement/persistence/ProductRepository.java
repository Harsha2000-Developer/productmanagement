package com.ecommerce.productmanagement.persistence;

import com.ecommerce.productmanagement.domain.ProductEntity;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Product persistence. */
public interface ProductRepository extends JpaRepository<ProductEntity, UUID> {

    /**
     * Active products only.
     *
     * @param page page request
     * @return one page
     */
    Page<ProductEntity> findByActiveTrue(Pageable page);

    /**
     * Active products whose name contains the text, ignoring case.
     *
     * @param name text to find
     * @param page page request
     * @return one page
     */
    Page<ProductEntity> findByActiveTrueAndNameContainingIgnoreCase(String name, Pageable page);

    /**
     * All products whose name contains the text, ignoring case.
     *
     * @param name text to find
     * @param page page request
     * @return one page
     */
    Page<ProductEntity> findByNameContainingIgnoreCase(String name, Pageable page);
}

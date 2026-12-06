package com.ecommerce.productmanagement.events;

/** Kafka topic names used by this service. */
public final class Topics {

    /** Product catalog events, keyed by product ID. */
    public static final String PRODUCTS = "products.v1";

    private Topics() {}
}

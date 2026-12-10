package com.ecommerce.productmanagement.event;

/** Kafka topic names used by this service. */
public final class KafkaTopics {

    /** Product catalog events, keyed by product ID. */
    public static final String PRODUCTS = "products.v1";

    private KafkaTopics() {}
}

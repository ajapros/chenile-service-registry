package org.chenile.service.registry.policytest;

/** A test service whose controller declares policies with {@link RateLimit}. */
public interface PolicyTestService {
    String ship(String orderId);
}

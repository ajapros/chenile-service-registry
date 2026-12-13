package org.chenile.service.registry.policytest;

public class PolicyTestServiceImpl implements PolicyTestService {
    @Override
    public String ship(String orderId) {
        return "shipped " + orderId;
    }
}

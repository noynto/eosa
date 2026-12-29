package me.noynto.eosa.infrastructure.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RequestRateLimiterTest {

    @Test
    void clientOf_takesTheAddressAddedByTheProxyNotTheOnesTheClientSent() {
        assertEquals("203.0.113.9", RequestRateLimiter.clientOf("10.0.0.1, 198.51.100.7, 203.0.113.9", "10.1.1.1"));
    }

    @Test
    void clientOf_aSingleValueIsTheClient() {
        assertEquals("203.0.113.9", RequestRateLimiter.clientOf("203.0.113.9", "10.1.1.1"));
    }

    @Test
    void clientOf_fallsBackToTheConnectionAddress() {
        assertEquals("10.1.1.1", RequestRateLimiter.clientOf(null, "10.1.1.1"));
        assertEquals("10.1.1.1", RequestRateLimiter.clientOf(" ", "10.1.1.1"));
        assertEquals("10.1.1.1", RequestRateLimiter.clientOf(",", "10.1.1.1"));
    }

}

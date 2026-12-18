package me.noynto.eosa.infrastructure.fetch.stripe.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StripeHttpClientTest {

    private record Payload(String id) {
    }

    @SuppressWarnings("unchecked")
    private StripeHttpClient clientAnswering(int status, String body) throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        when(httpClient.send(any(), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        return new StripeHttpClient(httpClient, new StripeProperties("sk_test_x", "https://shop/success", "https://shop/cart"));
    }

    @Test
    void getOrThrow_failsOnAnErrorResponseInsteadOfReturningAnEmptyObject() throws Exception {
        var client = clientAnswering(401, "{\"error\":{\"message\":\"Invalid API Key\"}}");

        assertThrows(IOException.class, () -> client.getOrThrow("/v1/checkout/sessions/cs_1", Payload.class));
    }

    @Test
    void getOrThrow_failsOnAStripeOutage() throws Exception {
        var client = clientAnswering(503, "");

        assertThrows(IOException.class, () -> client.getOrThrow("/v1/checkout/sessions/cs_1", Payload.class));
    }

    @Test
    void getOrThrow_readsASuccessfulResponse() throws Exception {
        var client = clientAnswering(200, "{\"id\":\"cs_1\"}");

        assertEquals("cs_1", client.getOrThrow("/v1/checkout/sessions/cs_1", Payload.class).id());
    }

}

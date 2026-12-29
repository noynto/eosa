package me.noynto.eosa.infrastructure.fetch.stripe.config;

import com.google.gson.Gson;

import java.io.IOException;

/** Stripe a répondu par une erreur ; le message contient sa réponse. */
public class StripeRefusedException extends IOException {

    private final int statusCode;

    public StripeRefusedException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public int statusCode() {
        return statusCode;
    }

    /** L'explication donnée par Stripe (en anglais), ou le code HTTP à défaut. */
    public String stripeMessage() {
        String message = getMessage();
        int start = message.indexOf('{');
        if (start >= 0) {
            try {
                ErrorBody body = new Gson().fromJson(message.substring(start), ErrorBody.class);
                if (body != null && body.error() != null && body.error().message() != null) {
                    return body.error().message();
                }
            } catch (RuntimeException e) {
                // Réponse illisible : le code HTTP suffit.
            }
        }
        return "erreur " + statusCode;
    }

    private record ErrorBody(Error error) {
    }

    private record Error(String message) {
    }

}

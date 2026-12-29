package me.noynto.eosa.checkout;

import java.util.Optional;

public interface ConnectedAccountProvider {

    /** Vide si Stripe ne connaît pas ce compte ; lève une exception si Stripe ne répond pas. */
    Optional<ConnectedAccount> read(String accountId);

}

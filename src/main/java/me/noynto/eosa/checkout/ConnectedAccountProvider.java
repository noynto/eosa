package me.noynto.eosa.checkout;

import java.util.Optional;

public interface ConnectedAccountProvider {

    /** Vide si Stripe ne connaît pas ce compte ; lève une exception si Stripe ne répond pas. */
    Optional<ConnectedAccount> read(String accountId);

    /** Crée le compte et le rend avec son identifiant ; lève une exception si Stripe le refuse. */
    ConnectedAccount write(ConnectedAccount account);

}

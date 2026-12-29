package me.noynto.eosa.checkout;

import java.util.Optional;
import java.util.stream.Stream;

public interface TransferProvider {

    /** Les transferts d'un groupe, sans ceux annulés depuis Stripe. */
    Stream<String> readIds(String group);

    Optional<Transfer> read(String transferId);

    /** Fait le transfert et le rend avec son identifiant ; lève une exception si Stripe le refuse. */
    Transfer write(Transfer transfer);

}

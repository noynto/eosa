package me.noynto.eosa.checkout;

import java.util.Optional;
import java.util.stream.Stream;

public interface TransferProvider {

    /** Les transferts d'un groupe, sans ceux annulés depuis Stripe. */
    Stream<String> readIds(String group);

    Optional<Transfer> read(String transferId);

    /**
     * Fait le transfert et le rend avec son identifiant ; lève {@link TransferRefusedException} si Stripe le refuse,
     * une autre exception si l'on ne sait pas s'il a eu lieu.
     */
    Transfer write(Transfer transfer);

}

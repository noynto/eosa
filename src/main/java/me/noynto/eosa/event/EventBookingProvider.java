package me.noynto.eosa.event;

import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

public interface EventBookingProvider {

    /**
     * Identifiants des réservations, de la plus ancienne à la plus récente. Chaque filtre est ignoré
     * s'il est null ; l'e-mail est comparé sans tenir compte de la casse.
     */
    Stream<EventBookingId> readIds(EventId eventId, Set<EventBookingState> states,
                                      String email, String token);

    /** Identifiants des réservations dont le remboursement est dans l'un de ces états, de la plus ancienne à la plus récente. */
    Stream<EventBookingId> readIdsByRefundState(Set<EventRefundState> refundStates);

    Optional<EventBooking> read(EventBookingId eventBookingId);

    EventBooking write(EventBooking eventBooking);

    void delete(EventBookingId eventBookingId);

}

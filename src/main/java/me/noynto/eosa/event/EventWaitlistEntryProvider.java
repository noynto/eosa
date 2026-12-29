package me.noynto.eosa.event;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.EventWaitlistEntryId;

import java.util.Optional;
import java.util.stream.Stream;

public interface EventWaitlistEntryProvider {

    /**
     * Identifiants des inscriptions, de la plus ancienne à la plus récente. Chaque filtre est ignoré
     * s'il est null ; l'e-mail est comparé sans tenir compte de la casse ; {@code waiting} à true ne
     * garde que les inscriptions encore en attente.
     */
    Stream<EventWaitlistEntryId> readIds(EventId eventId, String email, String token, Boolean waiting);

    Optional<EventWaitlistEntry> read(EventWaitlistEntryId eventWaitlistEntryId);

    EventWaitlistEntry write(EventWaitlistEntry eventWaitlistEntry);

    void delete(EventWaitlistEntryId eventWaitlistEntryId);

}

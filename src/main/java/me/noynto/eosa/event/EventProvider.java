package me.noynto.eosa.event;

import me.noynto.eosa.shared.EventId;

import java.util.Optional;
import java.util.stream.Stream;

public interface EventProvider {

    /**
     * Identifiants de toutes les sessions, par date de début croissante.
     */
    Stream<EventId> readIds();

    Optional<Event> read(EventId eventId);

    Event write(Event event);

}

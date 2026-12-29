package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventWaitlistEntry;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.util.List;

/**
 * Personnes encore en attente sur une session, par ordre d'inscription.
 */
public record ReadEventWaitlist(
        EventWaitlistEntryProvider eventWaitlistEntryProvider
) {

    public Result handle(Command command) {
        if (command.eventId == null || command.eventId.value() == null) {
            throw new RuntimeException("L'identifiant de l'évènement est nécessaire.");
        }
        return new Result(eventWaitlistEntryProvider.readIds(command.eventId(), null, null, true)
                .map(id -> eventWaitlistEntryProvider.read(id).orElseThrow())
                .toList());
    }

    public record Result(
            List<EventWaitlistEntry> entries
    ) {
    }

    public record Command(
            EventId eventId
    ) {
    }

}

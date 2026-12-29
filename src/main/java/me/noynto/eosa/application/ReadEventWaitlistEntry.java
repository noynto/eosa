package me.noynto.eosa.application;

import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntry;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

/**
 * Inscription en liste d'attente retrouvée par le jeton de son lien de désinscription.
 */
public record ReadEventWaitlistEntry(
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider
) {

    public Result handle(Command command) {
        if (command.token == null || command.token.isBlank()) {
            throw new RuntimeException("Le lien est incomplet.");
        }
        EventWaitlistEntry entry = eventWaitlistEntryProvider.readIds(null, null, command.token(), null)
                .findFirst()
                .flatMap(eventWaitlistEntryProvider::read)
                .orElseThrow(() -> new RuntimeException("Ce lien n'est pas valide."));
        Event event = eventProvider.read(entry.getEventId()).orElseThrow();
        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        return new Result(entry, event, collaborator);
    }

    public record Command(
            String token
    ) {
    }

    public record Result(
            EventWaitlistEntry entry,
            Event event,
            Collaborator collaborator
    ) {
    }

}

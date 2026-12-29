package me.noynto.eosa.application;

import me.noynto.eosa.event.EventWaitlistEntry;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.time.Clock;

/**
 * Désinscription de la liste d'attente, depuis le lien des e-mails « Place libérée ».
 */
public record LeaveEventWaitlist(
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        Clock clock
) {

    public Result handle(Command command) {
        if (command.token == null || command.token.isBlank()) {
            throw new RuntimeException("Le lien est incomplet.");
        }
        EventWaitlistEntry entry = eventWaitlistEntryProvider.readIds(null, null, command.token(), null)
                .findFirst()
                .flatMap(eventWaitlistEntryProvider::read)
                .orElseThrow(() -> new RuntimeException("Ce lien n'est pas valide."));
        if (entry.isWaiting()) {
            entry.setRemovedAt(clock.instant());
            eventWaitlistEntryProvider.write(entry);
        }
        return new Result(entry);
    }

    public record Result(
            EventWaitlistEntry entry
    ) {
    }

    public record Command(
            String token
    ) {
    }

}

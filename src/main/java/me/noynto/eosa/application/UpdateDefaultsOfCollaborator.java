package me.noynto.eosa.application;

import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

public record UpdateDefaultsOfCollaborator(
        CollaboratorProvider collaboratorProvider
) {

    public Result handle(Command command) {
        if (command.collaboratorId == null || command.collaboratorId.value() == null) {
            throw new RuntimeException("L'identifiant du collaborateur est nécessaire.");
        }
        Event.checkCapacity(command.defaultCapacity());
        Event.checkDuration(command.defaultDurationMinutes());
        Event.checkBookingAmount(command.defaultBookingAmountCents());

        Collaborator collaborator = collaboratorProvider.read(command.collaboratorId)
                .orElseThrow(() -> new RuntimeException("Le collaborateur " + command.collaboratorId.value() + " n'existe pas."));

        collaborator.setDefaultCapacity(command.defaultCapacity());
        collaborator.setDefaultDurationMinutes(command.defaultDurationMinutes());
        // Les sessions existantes gardent le montant copié à leur création.
        collaborator.setDefaultBookingAmountCents(command.defaultBookingAmountCents());
        return new Result(collaboratorProvider.write(collaborator));
    }

    public record Result(
            Collaborator collaborator
    ) {
    }

    public record Command(
            CollaboratorId collaboratorId,
            Integer defaultCapacity,
            Integer defaultDurationMinutes,
            Integer defaultBookingAmountCents
    ) {
    }

}

package me.noynto.eosa.application;

import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

public record ReadCollaborator(
        CollaboratorProvider collaboratorProvider
) {

    public Result handle(Command command) {
        if (command.collaboratorId == null || command.collaboratorId.value() == null) {
            throw new RuntimeException("L'identifiant du lieu est nécessaire.");
        }
        return new Result(collaboratorProvider.read(command.collaboratorId())
                .orElseThrow(() -> new RuntimeException("Le lieu " + command.collaboratorId.value() + " n'existe pas.")));
    }

    public record Result(
            Collaborator collaborator
    ) {
    }

    public record Command(
            CollaboratorId collaboratorId
    ) {
    }

}

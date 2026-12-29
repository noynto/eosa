package me.noynto.eosa.application;

import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

/**
 * Un collaborateur n'est jamais supprimé : archivé, il n'est plus proposé pour de nouvelles sessions
 * mais reste rattaché à ses sessions passées.
 */
public record ArchiveCollaborator(
        CollaboratorProvider collaboratorProvider
) {

    public Result handle(Command command) {
        if (command.collaboratorId == null || command.collaboratorId.value() == null) {
            throw new RuntimeException("L'identifiant du collaborateur est nécessaire.");
        }

        Collaborator collaborator = collaboratorProvider.read(command.collaboratorId)
                .orElseThrow(() -> new RuntimeException("Le collaborateur " + command.collaboratorId.value() + " n'existe pas."));

        collaborator.setArchived(true);
        return new Result(collaboratorProvider.write(collaborator));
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

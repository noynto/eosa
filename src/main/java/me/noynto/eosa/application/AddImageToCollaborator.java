package me.noynto.eosa.application;

import me.noynto.eosa.image.Image;
import me.noynto.eosa.image.ImageProvider;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

public record AddImageToCollaborator(
        CollaboratorProvider collaboratorProvider,
        ImageProvider imageProvider
) {

    public Result handle(Command command) {
        if (command.collaboratorId == null || command.collaboratorId.value() == null) {
            throw new RuntimeException("L'identifiant du collaborateur sur lequel ajouter une photo est nécessaire.");
        }
        if (command.image == null) {
            throw new RuntimeException("Une photo est nécessaire.");
        }
        if (!Image.ACCEPTED_FORMATS.contains(command.image.getFormat())) {
            throw new RuntimeException("Le format de la photo n'est pas accepté : JPEG, PNG, WebP ou AVIF.");
        }

        Collaborator collaborator = collaboratorProvider.read(command.collaboratorId())
                .orElseThrow(() -> new RuntimeException("Le collaborateur " + command.collaboratorId.value() + " n'existe pas."));

        Image uploaded = imageProvider.upload(command.image());
        collaborator.setImageId(uploaded.getId());

        return new Result(collaboratorProvider.write(collaborator));
    }

    public record Result(
            Collaborator collaborator
    ) {
    }

    public record Command(
            CollaboratorId collaboratorId,
            Image image
    ) {
    }

}

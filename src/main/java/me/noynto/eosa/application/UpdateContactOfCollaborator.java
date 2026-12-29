package me.noynto.eosa.application;

import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.shared.CollaboratorId;

public record UpdateContactOfCollaborator(
        CollaboratorProvider collaboratorProvider
) {

    public Result handle(Command command) {
        String email = blankToNull(command.email());
        if (email != null && !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new RuntimeException("L'adresse e-mail du contact n'est pas valide.");
        }
        Collaborator collaborator = collaboratorProvider.read(command.collaboratorId())
                .orElseThrow(() -> new RuntimeException("Ce collaborateur n'existe pas."));
        collaborator.setContactName(blankToNull(command.name()));
        collaborator.setContactEmail(email);
        collaborator.setContactPhone(blankToNull(command.phone()));
        return new Result(collaboratorProvider.write(collaborator));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public record Command(
            CollaboratorId collaboratorId,
            String name,
            String email,
            String phone
    ) {
    }

    public record Result(
            Collaborator collaborator
    ) {
    }

}

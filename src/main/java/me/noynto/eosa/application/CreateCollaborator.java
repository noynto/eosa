package me.noynto.eosa.application;

import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

public record CreateCollaborator(
        CollaboratorProvider collaboratorProvider
) {

    public static final int DEFAULT_CAPACITY = 8;
    public static final int DEFAULT_DURATION_MINUTES = 120;

    public Result handle(Command command) {
        if (command.name == null || command.name.isBlank()) {
            throw new RuntimeException("Le nom du collaborateur est requis.");
        }
        if (command.address == null || command.address.isBlank()) {
            throw new RuntimeException("L'adresse du collaborateur est requise.");
        }
        if (command.postalCode == null || command.postalCode.isBlank()) {
            throw new RuntimeException("Le code postal du collaborateur est requis.");
        }
        if (command.city == null || command.city.isBlank()) {
            throw new RuntimeException("La ville du collaborateur est requise.");
        }

        Collaborator collaborator = new Collaborator();
        collaborator.setName(command.name().strip());
        collaborator.setAddress(command.address().strip());
        collaborator.setPostalCode(command.postalCode().strip());
        collaborator.setCity(command.city().strip());
        collaborator.setDefaultCapacity(DEFAULT_CAPACITY);
        collaborator.setDefaultDurationMinutes(DEFAULT_DURATION_MINUTES);
        return new Result(collaboratorProvider.write(collaborator));
    }

    public record Result(
            Collaborator collaborator
    ) {
    }

    public record Command(
            String name,
            String address,
            String postalCode,
            String city
    ) {
    }

}

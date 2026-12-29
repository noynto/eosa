package me.noynto.eosa.application;

import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

import java.net.URI;
import java.net.URISyntaxException;

public record UpdateCollaborator(
        CollaboratorProvider collaboratorProvider
) {

    public Result handle(Command command) {
        if (command.collaboratorId == null || command.collaboratorId.value() == null) {
            throw new RuntimeException("L'identifiant du collaborateur est nécessaire.");
        }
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
        String linkUrl = blankToNull(command.linkUrl());
        if (linkUrl != null && !isWebUrl(linkUrl)) {
            throw new RuntimeException("Le lien doit être une adresse web commençant par https:// ou http://.");
        }

        Collaborator collaborator = collaboratorProvider.read(command.collaboratorId)
                .orElseThrow(() -> new RuntimeException("Le collaborateur " + command.collaboratorId.value() + " n'existe pas."));

        collaborator.setName(command.name().strip());
        collaborator.setDescription(blankToNull(command.description()));
        collaborator.setAddress(command.address().strip());
        collaborator.setPostalCode(command.postalCode().strip());
        collaborator.setCity(command.city().strip());
        collaborator.setLinkUrl(linkUrl);
        return new Result(collaboratorProvider.write(collaborator));
    }

    public record Result(
            Collaborator collaborator
    ) {
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    // Le lien est rendu dans un href : seuls http et https sont acceptés (pas de javascript:…).
    private static boolean isWebUrl(String value) {
        try {
            URI uri = new URI(value);
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null;
        } catch (URISyntaxException e) {
            return false;
        }
    }

    public record Command(
            CollaboratorId collaboratorId,
            String name,
            String description,
            String address,
            String postalCode,
            String city,
            String linkUrl
    ) {
    }

}

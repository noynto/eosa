package me.noynto.eosa.event;

import me.noynto.eosa.shared.CollaboratorId;

import java.util.Optional;
import java.util.stream.Stream;

public interface CollaboratorProvider {

    /**
     * Identifiants des lieux, les lieux actifs d'abord, puis par nom.
     */
    Stream<CollaboratorId> readIds();

    Optional<Collaborator> read(CollaboratorId collaboratorId);

    Collaborator write(Collaborator collaborator);

}

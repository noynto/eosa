package me.noynto.eosa.application;

import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

import java.util.List;

public record ReadCollaborators(
        CollaboratorProvider collaboratorProvider
) {

    public Result handle() {
        return new Result(collaboratorProvider.readIds()
                .map(id -> collaboratorProvider.read(id).orElseThrow())
                .toList());
    }

    public record Result(
            List<Collaborator> collaborators
    ) {
    }

}

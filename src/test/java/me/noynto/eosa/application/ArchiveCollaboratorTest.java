package me.noynto.eosa.application;

import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArchiveCollaboratorTest {

    @Mock CollaboratorProvider collaboratorProvider;

    private final CollaboratorId collaboratorId = new CollaboratorId("abc");

    @Test
    void handle_marksCollaboratorAsArchived() {
        var collaborator = new Collaborator();
        collaborator.setId(collaboratorId);
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator));
        when(collaboratorProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = new ArchiveCollaborator(collaboratorProvider).handle(new ArchiveCollaborator.Command(collaboratorId)).collaborator();

        assertTrue(result.isArchived());
        verify(collaboratorProvider).write(argThat(Collaborator::isArchived));
    }

    @Test
    void handle_throwsWhenCollaboratorIdIsNull() {
        assertThrows(RuntimeException.class, () ->
                new ArchiveCollaborator(collaboratorProvider).handle(new ArchiveCollaborator.Command(null))
        );
    }

    @Test
    void handle_throwsWhenCollaboratorNotFound() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () ->
                new ArchiveCollaborator(collaboratorProvider).handle(new ArchiveCollaborator.Command(collaboratorId))
        );
    }

}

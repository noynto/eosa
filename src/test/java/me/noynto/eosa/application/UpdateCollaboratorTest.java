package me.noynto.eosa.application;

import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UpdateCollaboratorTest {

    @Mock CollaboratorProvider collaboratorProvider;

    private final CollaboratorId collaboratorId = new CollaboratorId("abc");

    @Test
    void handle_updatesAllInformation() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaboratorWith(collaboratorId)));
        when(collaboratorProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = new UpdateCollaborator(collaboratorProvider).handle(new UpdateCollaborator.Command(
                collaboratorId, "Café des Arts", " Un café cosy. ", "12 rue Stanislas", "54000", "Nancy",
                "https://www.instagram.com/cafedesarts"
        )).collaborator();

        assertEquals("Café des Arts", result.getName());
        assertEquals("Un café cosy.", result.getDescription());
        assertEquals("12 rue Stanislas", result.getAddress());
        assertEquals("54000", result.getPostalCode());
        assertEquals("Nancy", result.getCity());
        assertEquals("https://www.instagram.com/cafedesarts", result.getLinkUrl());
    }

    @Test
    void handle_clearsBlankOptionalFields() {
        var collaborator = collaboratorWith(collaboratorId);
        collaborator.setDescription("Ancienne présentation");
        collaborator.setLinkUrl("https://example.com");
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator));
        when(collaboratorProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = new UpdateCollaborator(collaboratorProvider).handle(new UpdateCollaborator.Command(
                collaboratorId, "Café des Arts", "  ", "12 rue Stanislas", "54000", "Nancy", ""
        )).collaborator();

        assertNull(result.getDescription());
        assertNull(result.getLinkUrl());
    }

    @ParameterizedTest
    @ValueSource(strings = {"javascript:alert(1)", "www.instagram.com/cafe", "ftp://example.com", "https://"})
    void handle_throwsWhenLinkIsNotAWebUrl(String linkUrl) {
        assertThrows(RuntimeException.class, () ->
                new UpdateCollaborator(collaboratorProvider).handle(new UpdateCollaborator.Command(
                        collaboratorId, "Café des Arts", null, "12 rue Stanislas", "54000", "Nancy", linkUrl
                ))
        );
        verify(collaboratorProvider, never()).write(any());
    }

    @Test
    void handle_throwsWhenNameIsBlank() {
        assertThrows(RuntimeException.class, () ->
                new UpdateCollaborator(collaboratorProvider).handle(new UpdateCollaborator.Command(
                        collaboratorId, " ", null, "12 rue Stanislas", "54000", "Nancy", null
                ))
        );
    }

    @Test
    void handle_throwsWhenCollaboratorIdIsNull() {
        assertThrows(RuntimeException.class, () ->
                new UpdateCollaborator(collaboratorProvider).handle(new UpdateCollaborator.Command(
                        null, "Café des Arts", null, "12 rue Stanislas", "54000", "Nancy", null
                ))
        );
    }

    @Test
    void handle_throwsWhenCollaboratorNotFound() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () ->
                new UpdateCollaborator(collaboratorProvider).handle(new UpdateCollaborator.Command(
                        collaboratorId, "Café des Arts", null, "12 rue Stanislas", "54000", "Nancy", null
                ))
        );
    }

    private Collaborator collaboratorWith(CollaboratorId id) {
        var collaborator = new Collaborator();
        collaborator.setId(id);
        return collaborator;
    }

}

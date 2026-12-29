package me.noynto.eosa.application;

import me.noynto.eosa.image.Image;
import me.noynto.eosa.image.ImageProvider;
import me.noynto.eosa.shared.ImageId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddImageToCollaboratorTest {

    @Mock CollaboratorProvider collaboratorProvider;
    @Mock ImageProvider imageProvider;

    private final CollaboratorId collaboratorId = new CollaboratorId("abc");

    @Test
    void handle_uploadsImageAndAttachesItToCollaborator() {
        var collaborator = new Collaborator();
        collaborator.setId(collaboratorId);
        var uploaded = new Image();
        uploaded.setId(new ImageId("img-1"));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator));
        when(imageProvider.upload(any())).thenReturn(uploaded);
        when(collaboratorProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = new AddImageToCollaborator(collaboratorProvider, imageProvider).handle(
                new AddImageToCollaborator.Command(collaboratorId, imageOfFormat("image/webp"))
        ).collaborator();

        assertEquals(new ImageId("img-1"), result.getImageId());
    }

    @Test
    void handle_throwsWithoutUploadingWhenFormatIsNotAccepted() {
        assertThrows(RuntimeException.class, () ->
                new AddImageToCollaborator(collaboratorProvider, imageProvider).handle(
                        new AddImageToCollaborator.Command(collaboratorId, imageOfFormat("text/html"))
                )
        );
        verify(imageProvider, never()).upload(any());
    }

    @Test
    void handle_throwsWhenImageIsNull() {
        assertThrows(RuntimeException.class, () ->
                new AddImageToCollaborator(collaboratorProvider, imageProvider).handle(
                        new AddImageToCollaborator.Command(collaboratorId, null)
                )
        );
        verify(imageProvider, never()).upload(any());
    }

    @Test
    void handle_throwsWithoutUploadingWhenCollaboratorNotFound() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () ->
                new AddImageToCollaborator(collaboratorProvider, imageProvider).handle(
                        new AddImageToCollaborator.Command(collaboratorId, imageOfFormat("image/jpeg"))
                )
        );
        verify(imageProvider, never()).upload(any());
    }

    private static Image imageOfFormat(String format) {
        var image = new Image();
        image.setFormat(format);
        return image;
    }

}

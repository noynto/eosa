package me.noynto.eosa.application;

import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Event;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UpdateDefaultsOfCollaboratorTest {

    @Mock CollaboratorProvider collaboratorProvider;

    private final CollaboratorId collaboratorId = new CollaboratorId("abc");

    @Test
    void handle_updatesCapacityAndDuration() {
        var collaborator = new Collaborator();
        collaborator.setId(collaboratorId);
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator));
        when(collaboratorProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = new UpdateDefaultsOfCollaborator(collaboratorProvider).handle(
                new UpdateDefaultsOfCollaborator.Command(collaboratorId, 12, 150, null)
        ).collaborator();

        assertEquals(12, result.getDefaultCapacity());
        assertEquals(150, result.getDefaultDurationMinutes());
    }

    @Test
    void handle_updatesTheDefaultDeposit() {
        var collaborator = new Collaborator();
        collaborator.setId(collaboratorId);
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator));
        when(collaboratorProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = new UpdateDefaultsOfCollaborator(collaboratorProvider).handle(
                new UpdateDefaultsOfCollaborator.Command(collaboratorId, 12, 150, 500)
        ).collaborator();

        assertEquals(500, result.getDefaultBookingAmountCents());
    }

    @Test
    void handle_refusesADepositThatReachesTheBraceletPrice() {
        assertThrows(RuntimeException.class, () ->
                new UpdateDefaultsOfCollaborator(collaboratorProvider).handle(
                        new UpdateDefaultsOfCollaborator.Command(collaboratorId, 12, 150, 2300)
                )
        );
        verifyNoInteractions(collaboratorProvider);
    }

    @Test
    void handle_throwsWhenCapacityIsMissing() {
        assertThrows(RuntimeException.class, () ->
                new UpdateDefaultsOfCollaborator(collaboratorProvider).handle(
                        new UpdateDefaultsOfCollaborator.Command(collaboratorId, null, 120, null)
                )
        );
        verifyNoInteractions(collaboratorProvider);
    }

    @Test
    void handle_throwsWhenCapacityIsZero() {
        assertThrows(RuntimeException.class, () ->
                new UpdateDefaultsOfCollaborator(collaboratorProvider).handle(
                        new UpdateDefaultsOfCollaborator.Command(collaboratorId, 0, 120, null)
                )
        );
    }

    @Test
    void handle_throwsWhenCapacityIsAboveMaximum() {
        assertThrows(RuntimeException.class, () ->
                new UpdateDefaultsOfCollaborator(collaboratorProvider).handle(
                        new UpdateDefaultsOfCollaborator.Command(collaboratorId, Event.MAX_CAPACITY + 1, 120, null)
                )
        );
    }

    @Test
    void handle_throwsWhenDurationIsTooShort() {
        assertThrows(RuntimeException.class, () ->
                new UpdateDefaultsOfCollaborator(collaboratorProvider).handle(
                        new UpdateDefaultsOfCollaborator.Command(collaboratorId, 8, Event.MIN_DURATION_MINUTES - 1, null)
                )
        );
    }

    @Test
    void handle_throwsWhenDurationIsTooLong() {
        assertThrows(RuntimeException.class, () ->
                new UpdateDefaultsOfCollaborator(collaboratorProvider).handle(
                        new UpdateDefaultsOfCollaborator.Command(collaboratorId, 8, Event.MAX_DURATION_MINUTES + 1, null)
                )
        );
    }

    @Test
    void handle_throwsWhenCollaboratorNotFound() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () ->
                new UpdateDefaultsOfCollaborator(collaboratorProvider).handle(
                        new UpdateDefaultsOfCollaborator.Command(collaboratorId, 8, 120, null)
                )
        );
    }

}

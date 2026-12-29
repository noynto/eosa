package me.noynto.eosa.application;

import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.EventJewelPrices;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreateEventTest {

    @Mock CollaboratorProvider collaboratorProvider;
    @Mock EventProvider eventProvider;

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-01T10:00:00Z"), ZoneOffset.UTC);
    private final CollaboratorId collaboratorId = new CollaboratorId("collaborator");
    private final LocalDateTime nextSaturday = LocalDateTime.of(2026, 11, 14, 14, 0);

    @Test
    void handle_createsScheduledSessionInParisTime() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(false)));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        Event result = createEvent().handle(
                new CreateEvent.Command(collaboratorId, nextSaturday, 90, 6, null, null, null, null, null, null)
        ).event();

        assertEquals(collaboratorId, result.getCollaboratorId());
        assertEquals(Instant.parse("2026-11-14T13:00:00Z"), result.getStartsAt());
        assertEquals(90, result.getDurationMinutes());
        assertEquals(6, result.getCapacity());
        assertEquals(EventState.SCHEDULED, result.getState());
    }

    @Test
    void handle_keepsTheCollaboratorBookingLink() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(false)));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        Event result = createEvent().handle(
                new CreateEvent.Command(collaboratorId, nextSaturday, null, null, "https://cafe.example/atelier", null, null, null, null, null)
        ).event();

        assertEquals("https://cafe.example/atelier", result.getExternalBookingUrl());
    }

    @Test
    void handle_treatsABlankBookingLinkAsNone() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(false)));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        Event result = createEvent().handle(
                new CreateEvent.Command(collaboratorId, nextSaturday, null, null, "   ", null, null, null, null, null)
        ).event();

        assertNull(result.getExternalBookingUrl());
    }

    @Test
    void handle_throwsWhenBookingLinkIsNotAWebAddress() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(false)));

        assertThrows(RuntimeException.class, () -> createEvent().handle(
                new CreateEvent.Command(collaboratorId, nextSaturday, null, null, "javascript:alert(1)", null, null, null, null, null)
        ));
        verify(eventProvider, never()).write(any());
    }

    @Test
    void handle_usesCollaboratorDefaultsWhenCapacityAndDurationAreMissing() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(false)));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        Event result = createEvent().handle(
                new CreateEvent.Command(collaboratorId, nextSaturday, null, null, null, null, null, null, null, null)
        ).event();

        assertEquals(10, result.getCapacity());
        assertEquals(150, result.getDurationMinutes());
    }

    @Test
    void handle_throwsWhenCollaboratorIsArchived() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(true)));

        assertThrows(RuntimeException.class, () -> createEvent().handle(
                new CreateEvent.Command(collaboratorId, nextSaturday, null, null, null, null, null, null, null, null)
        ));
        verify(eventProvider, never()).write(any());
    }

    @Test
    void handle_throwsWhenSessionStartsInThePast() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(false)));

        assertThrows(RuntimeException.class, () -> createEvent().handle(
                new CreateEvent.Command(collaboratorId, LocalDateTime.of(2026, 10, 31, 14, 0), null, null, null, null, null, null, null, null)
        ));
        verify(eventProvider, never()).write(any());
    }

    @Test
    void handle_throwsWhenCapacityIsOutOfBounds() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(false)));

        assertThrows(RuntimeException.class, () -> createEvent().handle(
                new CreateEvent.Command(collaboratorId, nextSaturday, 120, 0, null, null, null, null, null, null)
        ));
    }

    @Test
    void handle_throwsWhenStartIsMissing() {
        assertThrows(RuntimeException.class, () -> createEvent().handle(
                new CreateEvent.Command(collaboratorId, null, null, null, null, null, null, null, null, null)
        ));
    }

    @Test
    void handle_throwsWhenCollaboratorNotFound() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> createEvent().handle(
                new CreateEvent.Command(collaboratorId, nextSaturday, null, null, null, null, null, null, null, null)
        ));
    }

    private CreateEvent createEvent() {
        return new CreateEvent(collaboratorProvider, eventProvider, clock);
    }

    @Test
    void handle_createsACollaborativeEventWithItsActivityAndCancellationDelay() {
        var collaborator = collaborator(false);
        collaborator.setDefaultBookingAmountCents(1000);
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        Event result = createEvent().handle(new CreateEvent.Command(
                collaboratorId, nextSaturday, null, null, null, null, " Yoga ", "Séance douce", 1500, 48
        )).event();

        assertEquals("Bijoux & Yoga", result.getEventName());
        assertEquals(1500, result.getActivityAmountCents());
        assertEquals(2500, result.onlinePerPlaceCents());
        assertEquals(48, result.getCancellationHours());
    }

    @Test
    void handle_refusesAnActivityWithoutADeposit() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(false)));

        assertThrows(RuntimeException.class, () -> createEvent().handle(new CreateEvent.Command(
                collaboratorId, nextSaturday, null, null, null, null, "Yoga", null, 1500, null
        )));
        verifyNoInteractions(eventProvider);
    }

    @Test
    void handle_prefersTheAmountEnteredOverTheCollaboratorDefault() {
        var depositCollaborator = collaborator(false);
        depositCollaborator.setDefaultBookingAmountCents(1000);
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(depositCollaborator));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        Event result = createEvent().handle(
                new CreateEvent.Command(collaboratorId, nextSaturday, null, null, null, 1500, null, null, null, null)
        ).event();

        assertEquals(1500, result.getBookingAmountCents());
    }

    @Test
    void handle_leavesTheAmountEmptyWhenTheCollaboratorHasNone() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(false)));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        Event result = createEvent().handle(
                new CreateEvent.Command(collaboratorId, nextSaturday, null, null, null, null, null, null, null, null)
        ).event();

        assertNull(result.getBookingAmountCents());
    }

    @Test
    void handle_refusesADepositThatReachesTheBraceletPrice() {
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(false)));

        assertThrows(RuntimeException.class, () -> createEvent().handle(
                new CreateEvent.Command(collaboratorId, nextSaturday, null, null, null, EventJewelPrices.BRACELET_CENTS, null, null, null, null)
        ));
        verifyNoInteractions(eventProvider);
    }

    private Collaborator collaborator(boolean archived) {
        var collaborator = new Collaborator();
        collaborator.setId(collaboratorId);
        collaborator.setName("Café des Arts");
        collaborator.setDefaultCapacity(10);
        collaborator.setDefaultDurationMinutes(150);
        collaborator.setArchived(archived);
        return collaborator;
    }

}

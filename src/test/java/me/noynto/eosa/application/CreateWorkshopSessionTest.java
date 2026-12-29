package me.noynto.eosa.application;

import me.noynto.eosa.shared.WorkshopVenueId;
import me.noynto.eosa.workshop.WorkshopJewelPrices;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;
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
class CreateWorkshopSessionTest {

    @Mock WorkshopVenueProvider workshopVenueProvider;
    @Mock WorkshopSessionProvider workshopSessionProvider;

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-01T10:00:00Z"), ZoneOffset.UTC);
    private final WorkshopVenueId venueId = new WorkshopVenueId("venue");
    private final LocalDateTime nextSaturday = LocalDateTime.of(2026, 11, 14, 14, 0);

    @Test
    void handle_createsScheduledSessionInParisTime() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue(false)));
        when(workshopSessionProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        WorkshopSession result = createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, nextSaturday, 90, 6, null, null, null, null, null, null)
        ).session();

        assertEquals(venueId, result.getVenueId());
        assertEquals(Instant.parse("2026-11-14T13:00:00Z"), result.getStartsAt());
        assertEquals(90, result.getDurationMinutes());
        assertEquals(6, result.getCapacity());
        assertEquals(WorkshopSessionState.SCHEDULED, result.getState());
    }

    @Test
    void handle_keepsTheVenueBookingLink() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue(false)));
        when(workshopSessionProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        WorkshopSession result = createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, nextSaturday, null, null, "https://cafe.example/atelier", null, null, null, null, null)
        ).session();

        assertEquals("https://cafe.example/atelier", result.getExternalBookingUrl());
    }

    @Test
    void handle_treatsABlankBookingLinkAsNone() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue(false)));
        when(workshopSessionProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        WorkshopSession result = createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, nextSaturday, null, null, "   ", null, null, null, null, null)
        ).session();

        assertNull(result.getExternalBookingUrl());
    }

    @Test
    void handle_throwsWhenBookingLinkIsNotAWebAddress() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue(false)));

        assertThrows(RuntimeException.class, () -> createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, nextSaturday, null, null, "javascript:alert(1)", null, null, null, null, null)
        ));
        verify(workshopSessionProvider, never()).write(any());
    }

    @Test
    void handle_usesVenueDefaultsWhenCapacityAndDurationAreMissing() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue(false)));
        when(workshopSessionProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        WorkshopSession result = createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, nextSaturday, null, null, null, null, null, null, null, null)
        ).session();

        assertEquals(10, result.getCapacity());
        assertEquals(150, result.getDurationMinutes());
    }

    @Test
    void handle_throwsWhenVenueIsArchived() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue(true)));

        assertThrows(RuntimeException.class, () -> createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, nextSaturday, null, null, null, null, null, null, null, null)
        ));
        verify(workshopSessionProvider, never()).write(any());
    }

    @Test
    void handle_throwsWhenSessionStartsInThePast() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue(false)));

        assertThrows(RuntimeException.class, () -> createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, LocalDateTime.of(2026, 10, 31, 14, 0), null, null, null, null, null, null, null, null)
        ));
        verify(workshopSessionProvider, never()).write(any());
    }

    @Test
    void handle_throwsWhenCapacityIsOutOfBounds() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue(false)));

        assertThrows(RuntimeException.class, () -> createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, nextSaturday, 120, 0, null, null, null, null, null, null)
        ));
    }

    @Test
    void handle_throwsWhenStartIsMissing() {
        assertThrows(RuntimeException.class, () -> createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, null, null, null, null, null, null, null, null, null)
        ));
    }

    @Test
    void handle_throwsWhenVenueNotFound() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, nextSaturday, null, null, null, null, null, null, null, null)
        ));
    }

    private CreateWorkshopSession createWorkshopSession() {
        return new CreateWorkshopSession(workshopVenueProvider, workshopSessionProvider, clock);
    }

    @Test
    void handle_createsACollaborativeEventWithItsActivityAndCancellationDelay() {
        var venue = venue(false);
        venue.setDefaultBookingAmountCents(1000);
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue));
        when(workshopSessionProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        WorkshopSession result = createWorkshopSession().handle(new CreateWorkshopSession.Command(
                venueId, nextSaturday, null, null, null, null, " Yoga ", "Séance douce", 1500, 48
        )).session();

        assertEquals("Bijoux & Yoga", result.getEventName());
        assertEquals(1500, result.getActivityAmountCents());
        assertEquals(2500, result.onlinePerPlaceCents());
        assertEquals(48, result.getCancellationHours());
    }

    @Test
    void handle_refusesAnActivityWithoutADeposit() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue(false)));

        assertThrows(RuntimeException.class, () -> createWorkshopSession().handle(new CreateWorkshopSession.Command(
                venueId, nextSaturday, null, null, null, null, "Yoga", null, 1500, null
        )));
        verifyNoInteractions(workshopSessionProvider);
    }

    @Test
    void handle_prefersTheAmountEnteredOverTheVenueDefault() {
        var depositVenue = venue(false);
        depositVenue.setDefaultBookingAmountCents(1000);
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(depositVenue));
        when(workshopSessionProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        WorkshopSession result = createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, nextSaturday, null, null, null, 1500, null, null, null, null)
        ).session();

        assertEquals(1500, result.getBookingAmountCents());
    }

    @Test
    void handle_leavesTheAmountEmptyWhenTheVenueHasNone() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue(false)));
        when(workshopSessionProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        WorkshopSession result = createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, nextSaturday, null, null, null, null, null, null, null, null)
        ).session();

        assertNull(result.getBookingAmountCents());
    }

    @Test
    void handle_refusesADepositThatReachesTheBraceletPrice() {
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue(false)));

        assertThrows(RuntimeException.class, () -> createWorkshopSession().handle(
                new CreateWorkshopSession.Command(venueId, nextSaturday, null, null, null, WorkshopJewelPrices.BRACELET_CENTS, null, null, null, null)
        ));
        verifyNoInteractions(workshopSessionProvider);
    }

    private WorkshopVenue venue(boolean archived) {
        var venue = new WorkshopVenue();
        venue.setId(venueId);
        venue.setName("Café des Arts");
        venue.setDefaultCapacity(10);
        venue.setDefaultDurationMinutes(150);
        venue.setArchived(archived);
        return venue;
    }

}

package me.noynto.eosa.infrastructure.persistence;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.EventType;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

public record JdbcPersistedEvents(
        DataSource dataSource
) implements EventProvider {

    @Override
    public Stream<EventId> readIds() {
        String sql = "SELECT id FROM events ORDER BY starts_at";
        List<EventId> ids = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                ids.add(new EventId(resultSet.getString("id")));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire les sessions d'atelier.", e);
        }
        return ids.stream();
    }

    @Override
    public Optional<Event> read(EventId eventId) {
        UUID id;
        try {
            id = UUID.fromString(eventId.value());
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        String sql = """
                SELECT id, collaborator_id, starts_at, duration_minutes, capacity, state, cancelled_at, opening_announced_at,
                       external_booking_url, booking_amount_cents, activity_name, activity_description,
                       activity_amount_cents, cancellation_hours, payout_transfer_id, payout_cents, paid_out_at,
                       payout_attempts, type
                FROM events WHERE id = ?
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(toEvent(resultSet));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire la session d'atelier " + eventId.value() + ".", e);
        }
    }

    @Override
    public Event write(Event event) {
        if (event.getId() == null) {
            event.setId(new EventId(UUID.randomUUID().toString()));
        }
        String sql = """
                INSERT INTO events (id, collaborator_id, starts_at, duration_minutes, capacity, state, cancelled_at,
                                               opening_announced_at, external_booking_url, booking_amount_cents,
                                               activity_name, activity_description, activity_amount_cents,
                                               cancellation_hours, payout_transfer_id, payout_cents,
                                               paid_out_at, payout_attempts, type)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET collaborator_id = EXCLUDED.collaborator_id, starts_at = EXCLUDED.starts_at,
                    duration_minutes = EXCLUDED.duration_minutes, capacity = EXCLUDED.capacity,
                    state = EXCLUDED.state, cancelled_at = EXCLUDED.cancelled_at,
                    opening_announced_at = EXCLUDED.opening_announced_at,
                    external_booking_url = EXCLUDED.external_booking_url,
                    booking_amount_cents = EXCLUDED.booking_amount_cents,
                    activity_name = EXCLUDED.activity_name, activity_description = EXCLUDED.activity_description,
                    activity_amount_cents = EXCLUDED.activity_amount_cents,
                    cancellation_hours = EXCLUDED.cancellation_hours,
                    payout_transfer_id = EXCLUDED.payout_transfer_id, payout_cents = EXCLUDED.payout_cents,
                    paid_out_at = EXCLUDED.paid_out_at, payout_attempts = EXCLUDED.payout_attempts,
                    type = EXCLUDED.type
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, UUID.fromString(event.getId().value()));
            statement.setObject(2, UUID.fromString(event.getCollaboratorId().value()));
            statement.setObject(3, toOffsetDateTime(event.getStartsAt()));
            statement.setInt(4, event.getDurationMinutes());
            statement.setInt(5, event.getCapacity());
            statement.setString(6, event.getState().name());
            statement.setObject(7, toOffsetDateTime(event.getCancelledAt()));
            statement.setObject(8, toOffsetDateTime(event.getOpeningAnnouncedAt()));
            statement.setString(9, event.getExternalBookingUrl());
            statement.setObject(10, event.getBookingAmountCents());
            statement.setString(11, event.getActivityName());
            statement.setString(12, event.getActivityDescription());
            statement.setObject(13, event.getActivityAmountCents());
            statement.setInt(14, event.getCancellationHours());
            statement.setString(15, event.getPayoutTransferId());
            statement.setObject(16, event.getPayoutCents());
            statement.setObject(17, toOffsetDateTime(event.getPaidOutAt()));
            statement.setInt(18, event.getPayoutAttempts());
            statement.setString(19, event.getType().name());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Impossible d'écrire la session d'atelier " + event.getId().value() + ".", e);
        }
        return event;
    }

    private Event toEvent(ResultSet resultSet) throws SQLException {
        Event event = new Event();
        event.setId(new EventId(resultSet.getString("id")));
        event.setCollaboratorId(new CollaboratorId(resultSet.getString("collaborator_id")));
        event.setStartsAt(resultSet.getObject("starts_at", OffsetDateTime.class).toInstant());
        event.setDurationMinutes(resultSet.getInt("duration_minutes"));
        event.setCapacity(resultSet.getInt("capacity"));
        event.setState(EventState.valueOf(resultSet.getString("state")));
        OffsetDateTime cancelledAt = resultSet.getObject("cancelled_at", OffsetDateTime.class);
        if (cancelledAt != null) event.setCancelledAt(cancelledAt.toInstant());
        OffsetDateTime openingAnnouncedAt = resultSet.getObject("opening_announced_at", OffsetDateTime.class);
        if (openingAnnouncedAt != null) event.setOpeningAnnouncedAt(openingAnnouncedAt.toInstant());
        event.setExternalBookingUrl(resultSet.getString("external_booking_url"));
        event.setBookingAmountCents(resultSet.getObject("booking_amount_cents", Integer.class));
        event.setActivityName(resultSet.getString("activity_name"));
        event.setActivityDescription(resultSet.getString("activity_description"));
        event.setActivityAmountCents(resultSet.getObject("activity_amount_cents", Integer.class));
        event.setCancellationHours(resultSet.getInt("cancellation_hours"));
        OffsetDateTime paidOutAt = resultSet.getObject("paid_out_at", OffsetDateTime.class);
        if (paidOutAt != null) {
            event.markPaidOut(resultSet.getString("payout_transfer_id"), resultSet.getInt("payout_cents"),
                    paidOutAt.toInstant());
        }
        event.setPayoutAttempts(resultSet.getInt("payout_attempts"));
        event.setType(EventType.valueOf(resultSet.getString("type")));
        return event;
    }

    private static OffsetDateTime toOffsetDateTime(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }

}

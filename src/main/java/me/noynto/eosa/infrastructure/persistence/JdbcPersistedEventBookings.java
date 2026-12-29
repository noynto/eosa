package me.noynto.eosa.infrastructure.persistence;

import me.noynto.eosa.shared.GiftCardId;
import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventRefundState;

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
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

public record JdbcPersistedEventBookings(
        DataSource dataSource
) implements EventBookingProvider {

    @Override
    public Stream<EventBookingId> readIds(EventId eventId, Set<EventBookingState> states,
                                             String email, String token) {
        UUID eventUuid = null;
        if (eventId != null) {
            try {
                eventUuid = UUID.fromString(eventId.value());
            } catch (IllegalArgumentException e) {
                return Stream.empty();
            }
        }
        StringBuilder sql = new StringBuilder("SELECT id FROM event_bookings WHERE TRUE");
        List<Object> parameters = new ArrayList<>();
        if (eventUuid != null) {
            sql.append(" AND event_id = ?");
            parameters.add(eventUuid);
        }
        if (states != null && !states.isEmpty()) {
            sql.append(" AND state = ANY (?)");
            parameters.add(states.stream().map(Enum::name).toArray(String[]::new));
        }
        if (email != null) {
            sql.append(" AND LOWER(email) = LOWER(?)");
            parameters.add(email);
        }
        if (token != null) {
            sql.append(" AND cancel_token = ?");
            parameters.add(token);
        }
        sql.append(" ORDER BY created_at, id");

        List<EventBookingId> ids = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            for (int i = 0; i < parameters.size(); i++) {
                Object parameter = parameters.get(i);
                if (parameter instanceof String[] values) {
                    statement.setArray(i + 1, connection.createArrayOf("text", values));
                } else {
                    statement.setObject(i + 1, parameter);
                }
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    ids.add(new EventBookingId(resultSet.getString("id")));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire les réservations d'évènement.", e);
        }
        return ids.stream();
    }

    @Override
    public Stream<EventBookingId> readIdsByRefundState(Set<EventRefundState> refundStates) {
        if (refundStates == null || refundStates.isEmpty()) {
            return Stream.empty();
        }
        List<EventBookingId> ids = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id FROM event_bookings WHERE refund_state = ANY (?) ORDER BY created_at, id")) {
            statement.setArray(1, connection.createArrayOf("text", refundStates.stream().map(Enum::name).toArray(String[]::new)));
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    ids.add(new EventBookingId(resultSet.getString("id")));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire les remboursements des réservations d'atelier.", e);
        }
        return ids.stream();
    }

    @Override
    public Optional<EventBooking> read(EventBookingId eventBookingId) {
        UUID id;
        try {
            id = UUID.fromString(eventBookingId.value());
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        String sql = """
                SELECT id, event_id, first_name, last_name, email, phone, state, cancel_token,
                       created_at, confirmed_at, cancelled_at, confirmation_email_sent_at, cancellation_email_sent_at,
                       reminder_email_sent_at, seats, unit_booking_amount_cents, unit_activity_amount_cents,
                       stripe_checkout_session_id, gift_card_id, gift_card_cents,
                       refund_state, refund_requested_at, refunded_at, stripe_refund_id
                FROM event_bookings WHERE id = ?
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(toEventBooking(resultSet));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire la réservation d'évènement " + eventBookingId.value() + ".", e);
        }
    }

    @Override
    public EventBooking write(EventBooking eventBooking) {
        if (eventBooking.getId() == null) {
            eventBooking.setId(new EventBookingId(UUID.randomUUID().toString()));
        }
        String sql = """
                INSERT INTO event_bookings (id, event_id, first_name, last_name, email, phone, state, cancel_token,
                                               created_at, confirmed_at, cancelled_at, confirmation_email_sent_at,
                                               cancellation_email_sent_at, reminder_email_sent_at, seats,
                                               unit_booking_amount_cents, unit_activity_amount_cents,
                                               stripe_checkout_session_id, gift_card_id, gift_card_cents,
                                               refund_state, refund_requested_at, refunded_at, stripe_refund_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET first_name = EXCLUDED.first_name, last_name = EXCLUDED.last_name,
                    email = EXCLUDED.email, phone = EXCLUDED.phone, state = EXCLUDED.state,
                    cancel_token = EXCLUDED.cancel_token,
                    confirmed_at = EXCLUDED.confirmed_at, cancelled_at = EXCLUDED.cancelled_at,
                    confirmation_email_sent_at = EXCLUDED.confirmation_email_sent_at,
                    cancellation_email_sent_at = EXCLUDED.cancellation_email_sent_at,
                    reminder_email_sent_at = EXCLUDED.reminder_email_sent_at,
                    stripe_checkout_session_id = EXCLUDED.stripe_checkout_session_id,
                    gift_card_id = EXCLUDED.gift_card_id, gift_card_cents = EXCLUDED.gift_card_cents,
                    refund_state = EXCLUDED.refund_state, refund_requested_at = EXCLUDED.refund_requested_at,
                    refunded_at = EXCLUDED.refunded_at, stripe_refund_id = EXCLUDED.stripe_refund_id
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, UUID.fromString(eventBooking.getId().value()));
            statement.setObject(2, UUID.fromString(eventBooking.getEventId().value()));
            statement.setString(3, eventBooking.getFirstName());
            statement.setString(4, eventBooking.getLastName());
            statement.setString(5, eventBooking.getEmail());
            statement.setString(6, eventBooking.getPhone());
            statement.setString(7, eventBooking.getState().name());
            statement.setString(8, eventBooking.getToken());
            statement.setObject(9, toOffsetDateTime(eventBooking.getCreatedAt()));
            statement.setObject(10, toOffsetDateTime(eventBooking.getConfirmedAt()));
            statement.setObject(11, toOffsetDateTime(eventBooking.getCancelledAt()));
            statement.setObject(12, toOffsetDateTime(eventBooking.getConfirmationEmailSentAt()));
            statement.setObject(13, toOffsetDateTime(eventBooking.getCancellationEmailSentAt()));
            statement.setObject(14, toOffsetDateTime(eventBooking.getReminderEmailSentAt()));
            statement.setInt(15, eventBooking.getSeats());
            statement.setInt(16, eventBooking.getUnitBookingAmountCents());
            statement.setInt(17, eventBooking.getUnitActivityAmountCents());
            statement.setString(18, eventBooking.getStripeCheckoutSessionId());
            statement.setObject(19, eventBooking.getGiftCardId() == null ? null
                    : UUID.fromString(eventBooking.getGiftCardId().value()));
            statement.setInt(20, eventBooking.getGiftCardCents());
            statement.setString(21, eventBooking.getRefundState().name());
            statement.setObject(22, toOffsetDateTime(eventBooking.getRefundRequestedAt()));
            statement.setObject(23, toOffsetDateTime(eventBooking.getRefundedAt()));
            statement.setString(24, eventBooking.getStripeRefundId());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Impossible d'écrire la réservation d'évènement " + eventBooking.getId().value() + ".", e);
        }
        return eventBooking;
    }

    @Override
    public void delete(EventBookingId eventBookingId) {
        UUID id;
        try {
            id = UUID.fromString(eventBookingId.value());
        } catch (IllegalArgumentException e) {
            return;
        }
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM event_bookings WHERE id = ?")) {
            statement.setObject(1, id);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de supprimer la réservation d'évènement " + eventBookingId.value() + ".", e);
        }
    }

    private EventBooking toEventBooking(ResultSet resultSet) throws SQLException {
        EventBooking eventBooking = new EventBooking();
        eventBooking.setId(new EventBookingId(resultSet.getString("id")));
        eventBooking.setEventId(new EventId(resultSet.getString("event_id")));
        eventBooking.setFirstName(resultSet.getString("first_name"));
        eventBooking.setLastName(resultSet.getString("last_name"));
        eventBooking.setEmail(resultSet.getString("email"));
        eventBooking.setPhone(resultSet.getString("phone"));
        eventBooking.setState(EventBookingState.valueOf(resultSet.getString("state")));
        eventBooking.setToken(resultSet.getString("cancel_token"));
        eventBooking.setCreatedAt(toInstant(resultSet, "created_at"));
        eventBooking.setConfirmedAt(toInstant(resultSet, "confirmed_at"));
        eventBooking.setCancelledAt(toInstant(resultSet, "cancelled_at"));
        eventBooking.setConfirmationEmailSentAt(toInstant(resultSet, "confirmation_email_sent_at"));
        eventBooking.setCancellationEmailSentAt(toInstant(resultSet, "cancellation_email_sent_at"));
        eventBooking.setReminderEmailSentAt(toInstant(resultSet, "reminder_email_sent_at"));
        eventBooking.setSeats(resultSet.getInt("seats"));
        eventBooking.setUnitBookingAmountCents(resultSet.getInt("unit_booking_amount_cents"));
        eventBooking.setUnitActivityAmountCents(resultSet.getInt("unit_activity_amount_cents"));
        eventBooking.setStripeCheckoutSessionId(resultSet.getString("stripe_checkout_session_id"));
        String giftCardId = resultSet.getString("gift_card_id");
        eventBooking.setGiftCardId(giftCardId == null ? null : new GiftCardId(giftCardId));
        eventBooking.setGiftCardCents(resultSet.getInt("gift_card_cents"));
        eventBooking.setRefundState(EventRefundState.valueOf(resultSet.getString("refund_state")));
        eventBooking.setRefundRequestedAt(toInstant(resultSet, "refund_requested_at"));
        eventBooking.setRefundedAt(toInstant(resultSet, "refunded_at"));
        eventBooking.setStripeRefundId(resultSet.getString("stripe_refund_id"));
        return eventBooking;
    }

    private static Instant toInstant(ResultSet resultSet, String column) throws SQLException {
        OffsetDateTime value = resultSet.getObject(column, OffsetDateTime.class);
        return value != null ? value.toInstant() : null;
    }

    private static OffsetDateTime toOffsetDateTime(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }

}

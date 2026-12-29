package me.noynto.eosa.infrastructure.persistence;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.EventWaitlistEntryId;
import me.noynto.eosa.event.EventWaitlistEntry;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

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

public record JdbcPersistedEventWaitlistEntries(
        DataSource dataSource
) implements EventWaitlistEntryProvider {

    @Override
    public Stream<EventWaitlistEntryId> readIds(EventId eventId, String email, String token, Boolean waiting) {
        UUID eventUuid = null;
        if (eventId != null) {
            try {
                eventUuid = UUID.fromString(eventId.value());
            } catch (IllegalArgumentException e) {
                return Stream.empty();
            }
        }
        StringBuilder sql = new StringBuilder("SELECT id FROM event_waitlist_entries WHERE TRUE");
        List<Object> parameters = new ArrayList<>();
        if (eventUuid != null) {
            sql.append(" AND event_id = ?");
            parameters.add(eventUuid);
        }
        if (email != null) {
            sql.append(" AND LOWER(email) = LOWER(?)");
            parameters.add(email);
        }
        if (token != null) {
            sql.append(" AND unsubscribe_token = ?");
            parameters.add(token);
        }
        if (waiting != null) {
            sql.append(waiting ? " AND removed_at IS NULL" : " AND removed_at IS NOT NULL");
        }
        sql.append(" ORDER BY created_at, id");

        List<EventWaitlistEntryId> ids = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            for (int i = 0; i < parameters.size(); i++) {
                statement.setObject(i + 1, parameters.get(i));
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    ids.add(new EventWaitlistEntryId(resultSet.getString("id")));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire la liste d'attente des évènements.", e);
        }
        return ids.stream();
    }

    @Override
    public Optional<EventWaitlistEntry> read(EventWaitlistEntryId eventWaitlistEntryId) {
        UUID id;
        try {
            id = UUID.fromString(eventWaitlistEntryId.value());
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        String sql = """
                SELECT id, event_id, first_name, email, unsubscribe_token, created_at, last_notified_at, removed_at
                FROM event_waitlist_entries WHERE id = ?
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(toEventWaitlistEntry(resultSet));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire l'inscription en liste d'attente " + eventWaitlistEntryId.value() + ".", e);
        }
    }

    @Override
    public EventWaitlistEntry write(EventWaitlistEntry eventWaitlistEntry) {
        if (eventWaitlistEntry.getId() == null) {
            eventWaitlistEntry.setId(new EventWaitlistEntryId(UUID.randomUUID().toString()));
        }
        String sql = """
                INSERT INTO event_waitlist_entries (id, event_id, first_name, email, unsubscribe_token, created_at,
                                                       last_notified_at, removed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET first_name = EXCLUDED.first_name, email = EXCLUDED.email,
                    last_notified_at = EXCLUDED.last_notified_at, removed_at = EXCLUDED.removed_at
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, UUID.fromString(eventWaitlistEntry.getId().value()));
            statement.setObject(2, UUID.fromString(eventWaitlistEntry.getEventId().value()));
            statement.setString(3, eventWaitlistEntry.getFirstName());
            statement.setString(4, eventWaitlistEntry.getEmail());
            statement.setString(5, eventWaitlistEntry.getToken());
            statement.setObject(6, toOffsetDateTime(eventWaitlistEntry.getCreatedAt()));
            statement.setObject(7, toOffsetDateTime(eventWaitlistEntry.getLastNotifiedAt()));
            statement.setObject(8, toOffsetDateTime(eventWaitlistEntry.getRemovedAt()));
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Impossible d'écrire l'inscription en liste d'attente " + eventWaitlistEntry.getId().value() + ".", e);
        }
        return eventWaitlistEntry;
    }

    @Override
    public void delete(EventWaitlistEntryId eventWaitlistEntryId) {
        UUID id;
        try {
            id = UUID.fromString(eventWaitlistEntryId.value());
        } catch (IllegalArgumentException e) {
            return;
        }
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM event_waitlist_entries WHERE id = ?")) {
            statement.setObject(1, id);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de supprimer l'inscription en liste d'attente " + eventWaitlistEntryId.value() + ".", e);
        }
    }

    private EventWaitlistEntry toEventWaitlistEntry(ResultSet resultSet) throws SQLException {
        EventWaitlistEntry entry = new EventWaitlistEntry();
        entry.setId(new EventWaitlistEntryId(resultSet.getString("id")));
        entry.setEventId(new EventId(resultSet.getString("event_id")));
        entry.setFirstName(resultSet.getString("first_name"));
        entry.setEmail(resultSet.getString("email"));
        entry.setToken(resultSet.getString("unsubscribe_token"));
        entry.setCreatedAt(toInstant(resultSet, "created_at"));
        entry.setLastNotifiedAt(toInstant(resultSet, "last_notified_at"));
        entry.setRemovedAt(toInstant(resultSet, "removed_at"));
        return entry;
    }

    private static Instant toInstant(ResultSet resultSet, String column) throws SQLException {
        OffsetDateTime value = resultSet.getObject(column, OffsetDateTime.class);
        return value != null ? value.toInstant() : null;
    }

    private static OffsetDateTime toOffsetDateTime(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }

}

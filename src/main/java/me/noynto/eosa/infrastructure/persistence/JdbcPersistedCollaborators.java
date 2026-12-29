package me.noynto.eosa.infrastructure.persistence;

import me.noynto.eosa.shared.ImageId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

public record JdbcPersistedCollaborators(
        DataSource dataSource
) implements CollaboratorProvider {

    @Override
    public Stream<CollaboratorId> readIds() {
        String sql = "SELECT id FROM collaborators ORDER BY archived, LOWER(name)";
        List<CollaboratorId> ids = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                ids.add(new CollaboratorId(resultSet.getString("id")));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire les collaborateurs.", e);
        }
        return ids.stream();
    }

    @Override
    public Stream<CollaboratorId> readIds(String stripeSignupToken) {
        String sql = "SELECT id FROM collaborators WHERE stripe_signup_token = ?";
        List<CollaboratorId> ids = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, stripeSignupToken);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    ids.add(new CollaboratorId(resultSet.getString("id")));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire les collaborateurs.", e);
        }
        return ids.stream();
    }

    @Override
    public Optional<Collaborator> read(CollaboratorId collaboratorId) {
        UUID id;
        try {
            id = UUID.fromString(collaboratorId.value());
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        String sql = """
                SELECT id, name, description, address, postal_code, city, link_url, image_id,
                       default_capacity, default_duration_minutes, archived,
                       default_booking_amount_cents, stripe_account_id,
                       contact_name, contact_email, contact_phone, stripe_signup_token,
                       stripe_signup_expires_at
                FROM collaborators WHERE id = ?
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(toCollaborator(resultSet));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire le collaborateur " + collaboratorId.value() + ".", e);
        }
    }

    @Override
    public Collaborator write(Collaborator collaborator) {
        if (collaborator.getId() == null) {
            collaborator.setId(new CollaboratorId(UUID.randomUUID().toString()));
        }
        String sql = """
                INSERT INTO collaborators (id, name, description, address, postal_code, city, link_url, image_id,
                                             default_capacity, default_duration_minutes, archived,
                                             default_booking_amount_cents, stripe_account_id,
                                             contact_name, contact_email, contact_phone, stripe_signup_token,
                                             stripe_signup_expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, description = EXCLUDED.description,
                    address = EXCLUDED.address, postal_code = EXCLUDED.postal_code, city = EXCLUDED.city,
                    link_url = EXCLUDED.link_url, image_id = EXCLUDED.image_id,
                    default_capacity = EXCLUDED.default_capacity,
                    default_duration_minutes = EXCLUDED.default_duration_minutes, archived = EXCLUDED.archived,
                    default_booking_amount_cents = EXCLUDED.default_booking_amount_cents,
                    stripe_account_id = EXCLUDED.stripe_account_id,
                    contact_name = EXCLUDED.contact_name, contact_email = EXCLUDED.contact_email,
                    contact_phone = EXCLUDED.contact_phone, stripe_signup_token = EXCLUDED.stripe_signup_token,
                    stripe_signup_expires_at = EXCLUDED.stripe_signup_expires_at
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, UUID.fromString(collaborator.getId().value()));
            statement.setString(2, collaborator.getName());
            statement.setString(3, collaborator.getDescription());
            statement.setString(4, collaborator.getAddress());
            statement.setString(5, collaborator.getPostalCode());
            statement.setString(6, collaborator.getCity());
            statement.setString(7, collaborator.getLinkUrl());
            statement.setObject(8, collaborator.getImageId() != null ? UUID.fromString(collaborator.getImageId().value()) : null);
            statement.setInt(9, collaborator.getDefaultCapacity());
            statement.setInt(10, collaborator.getDefaultDurationMinutes());
            statement.setBoolean(11, collaborator.isArchived());
            statement.setObject(12, collaborator.getDefaultBookingAmountCents());
            statement.setString(13, collaborator.getStripeAccountId());
            statement.setString(14, collaborator.getContactName());
            statement.setString(15, collaborator.getContactEmail());
            statement.setString(16, collaborator.getContactPhone());
            statement.setString(17, collaborator.getStripeSignupToken());
            statement.setObject(18, collaborator.getStripeSignupExpiresAt() != null
                    ? collaborator.getStripeSignupExpiresAt().atOffset(ZoneOffset.UTC) : null);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Impossible d'écrire le collaborateur " + collaborator.getId().value() + ".", e);
        }
        return collaborator;
    }

    private Collaborator toCollaborator(ResultSet resultSet) throws SQLException {
        Collaborator collaborator = new Collaborator();
        collaborator.setId(new CollaboratorId(resultSet.getString("id")));
        collaborator.setName(resultSet.getString("name"));
        collaborator.setDescription(resultSet.getString("description"));
        collaborator.setAddress(resultSet.getString("address"));
        collaborator.setPostalCode(resultSet.getString("postal_code"));
        collaborator.setCity(resultSet.getString("city"));
        collaborator.setLinkUrl(resultSet.getString("link_url"));
        String imageId = resultSet.getString("image_id");
        if (imageId != null) collaborator.setImageId(new ImageId(imageId));
        collaborator.setDefaultCapacity(resultSet.getInt("default_capacity"));
        collaborator.setDefaultDurationMinutes(resultSet.getInt("default_duration_minutes"));
        collaborator.setArchived(resultSet.getBoolean("archived"));
        collaborator.setDefaultBookingAmountCents(resultSet.getObject("default_booking_amount_cents", Integer.class));
        collaborator.setStripeAccountId(resultSet.getString("stripe_account_id"));
        collaborator.setContactName(resultSet.getString("contact_name"));
        collaborator.setContactEmail(resultSet.getString("contact_email"));
        collaborator.setContactPhone(resultSet.getString("contact_phone"));
        collaborator.setStripeSignupToken(resultSet.getString("stripe_signup_token"));
        OffsetDateTime signupExpiresAt = resultSet.getObject("stripe_signup_expires_at", OffsetDateTime.class);
        if (signupExpiresAt != null) collaborator.setStripeSignupExpiresAt(signupExpiresAt.toInstant());
        return collaborator;
    }

}

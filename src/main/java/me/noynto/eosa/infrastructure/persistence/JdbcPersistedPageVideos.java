package me.noynto.eosa.infrastructure.persistence;

import me.noynto.eosa.pagevideo.PageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.shared.ImageId;
import me.noynto.eosa.shared.VideoId;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

public record JdbcPersistedPageVideos(
        DataSource dataSource
) implements PageVideoProvider {

    @Override
    public Optional<PageVideo> read(PageVideoPlacement placement) {
        String sql = "SELECT video_id, poster_image_id FROM page_videos WHERE placement = ?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, placement.name());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                String posterImageId = resultSet.getString("poster_image_id");
                return Optional.of(new PageVideo(placement, new VideoId(resultSet.getString("video_id")),
                        posterImageId == null ? null : new ImageId(posterImageId)));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire la vidéo de la page " + placement + ".", e);
        }
    }

    @Override
    public PageVideo write(PageVideo pageVideo) {
        String sql = """
                INSERT INTO page_videos (placement, video_id, poster_image_id) VALUES (?, ?, ?)
                ON CONFLICT (placement) DO UPDATE SET video_id = EXCLUDED.video_id, poster_image_id = EXCLUDED.poster_image_id
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, pageVideo.placement().name());
            statement.setObject(2, UUID.fromString(pageVideo.videoId().value()));
            statement.setObject(3, pageVideo.posterImageId() == null ? null : UUID.fromString(pageVideo.posterImageId().value()));
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Impossible d'écrire la vidéo de la page " + pageVideo.placement() + ".", e);
        }
        return pageVideo;
    }

    @Override
    public void delete(PageVideoPlacement placement) {
        String sql = "DELETE FROM page_videos WHERE placement = ?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, placement.name());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de retirer la vidéo de la page " + placement + ".", e);
        }
    }

}

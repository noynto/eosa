package me.noynto.eosa.application;

import me.noynto.eosa.pagevideo.PageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.shared.VideoId;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Ce que la page des ateliers montre d'emblée : sa vidéo et les prochaines sessions programmées, par date de début
 * croissante. La vidéo est lue avec la page, et non après coup, pour ne pas apparaître à la place de la photo.
 */
public record ReadWorkshopsPage(
        WorkshopSessionProvider workshopSessionProvider,
        PageVideoProvider pageVideoProvider,
        Clock clock
) {

    public Result handle() {
        Instant now = clock.instant();
        List<WorkshopSessionId> upcoming = workshopSessionProvider.readIds()
                .map(id -> workshopSessionProvider.read(id).orElseThrow())
                .filter(session -> session.getState() == WorkshopSessionState.SCHEDULED)
                .filter(session -> session.getStartsAt().isAfter(now))
                .map(WorkshopSession::getId)
                .toList();
        return new Result(upcoming, pageVideoProvider.read(PageVideoPlacement.WORKSHOPS).map(PageVideo::videoId));
    }

    public record Result(
            List<WorkshopSessionId> upcomingSessionIds,
            Optional<VideoId> videoId
    ) {
    }

}

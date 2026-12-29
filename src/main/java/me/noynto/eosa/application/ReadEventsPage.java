package me.noynto.eosa.application;

import me.noynto.eosa.pagevideo.PageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.shared.VideoId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Ce que la page des ateliers montre d'emblée : sa vidéo et les prochaines sessions programmées, par date de début
 * croissante. La vidéo est lue avec la page, et non après coup, pour ne pas apparaître à la place de la photo.
 */
public record ReadEventsPage(
        EventProvider eventProvider,
        PageVideoProvider pageVideoProvider,
        Clock clock
) {

    public Result handle() {
        Instant now = clock.instant();
        List<EventId> upcoming = eventProvider.readIds()
                .map(id -> eventProvider.read(id).orElseThrow())
                .filter(event -> event.getState() == EventState.SCHEDULED)
                .filter(event -> event.getStartsAt().isAfter(now))
                .map(Event::getId)
                .toList();
        return new Result(upcoming, pageVideoProvider.read(PageVideoPlacement.EVENTS).map(PageVideo::videoId));
    }

    public record Result(
            List<EventId> upcomingEventIds,
            Optional<VideoId> videoId
    ) {
    }

}

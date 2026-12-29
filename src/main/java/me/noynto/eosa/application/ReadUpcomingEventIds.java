package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Les prochaines sessions programmées, par date de début croissante : celles qui n'ont pas commencé et ne sont pas
 * annulées. Chaque carte se charge ensuite d'elle-même.
 */
public record ReadUpcomingEventIds(
        EventProvider eventProvider,
        Clock clock
) {

    public Result handle(Query query) {
        Instant now = clock.instant();
        List<EventId> ids = eventProvider.readIds()
                .map(id -> eventProvider.read(id).orElseThrow())
                .filter(event -> event.getState() == EventState.SCHEDULED)
                .filter(event -> event.getStartsAt().isAfter(now))
                .limit(query.limit())
                .map(event -> event.getId())
                .toList();
        return new Result(ids);
    }

    public record Result(
            List<EventId> eventIds
    ) {
    }

    public record Query(
            int limit
    ) {
    }

}

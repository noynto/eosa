package me.noynto.eosa.application;

import me.noynto.eosa.jewel.JewelProvider;
import me.noynto.eosa.jewel.JewelState;
import me.noynto.eosa.shared.JewelId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Ce que les moteurs de recherche doivent connaître : les bijoux publiés et les sessions d'atelier pas encore terminées
 * (une session annulée reste listée jusqu'à sa date, pour que Google affiche l'annulation).
 */
public record ReadSitemap(
        JewelProvider jewelProvider,
        EventProvider eventProvider,
        Clock clock
) {

    public Result handle() {
        Instant now = clock.instant();
        List<JewelId> jewelIds = jewelProvider.readIds(Set.of(JewelState.PUBLISHED), Set.of()).toList();
        List<EventId> eventIds = eventProvider.readIds()
                .map(id -> eventProvider.read(id).orElseThrow())
                .filter(event -> event.getEndsAt().isAfter(now))
                .map(Event::getId)
                .toList();
        return new Result(jewelIds, eventIds);
    }

    public record Result(
            List<JewelId> jewelIds,
            List<EventId> eventIds
    ) {
    }

}

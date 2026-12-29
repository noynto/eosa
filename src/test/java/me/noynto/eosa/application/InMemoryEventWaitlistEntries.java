package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.EventWaitlistEntryId;
import me.noynto.eosa.event.EventWaitlistEntry;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Liste d'attente en mémoire pour les tests, avec les mêmes filtres et le même ordre que la persistance JDBC.
 */
class InMemoryEventWaitlistEntries implements EventWaitlistEntryProvider {

    private final List<EventWaitlistEntry> entries = new ArrayList<>();

    @Override
    public Stream<EventWaitlistEntryId> readIds(EventId eventId, String email, String token, Boolean waiting) {
        return entries.stream()
                .filter(entry -> eventId == null || eventId.equals(entry.getEventId()))
                .filter(entry -> email == null || email.equalsIgnoreCase(entry.getEmail()))
                .filter(entry -> token == null || token.equals(entry.getToken()))
                .filter(entry -> waiting == null || waiting == entry.isWaiting())
                .sorted(Comparator.comparing(EventWaitlistEntry::getCreatedAt).thenComparing(entry -> entry.getId().value()))
                .map(EventWaitlistEntry::getId)
                .toList()
                .stream();
    }

    @Override
    public Optional<EventWaitlistEntry> read(EventWaitlistEntryId eventWaitlistEntryId) {
        return entries.stream().filter(entry -> entry.getId().equals(eventWaitlistEntryId)).findFirst();
    }

    @Override
    public EventWaitlistEntry write(EventWaitlistEntry eventWaitlistEntry) {
        if (eventWaitlistEntry.getId() == null) {
            eventWaitlistEntry.setId(new EventWaitlistEntryId(UUID.randomUUID().toString()));
        }
        entries.removeIf(entry -> entry.getId().equals(eventWaitlistEntry.getId()));
        entries.add(eventWaitlistEntry);
        return eventWaitlistEntry;
    }

    @Override
    public void delete(EventWaitlistEntryId eventWaitlistEntryId) {
        entries.removeIf(entry -> entry.getId().equals(eventWaitlistEntryId));
    }

    List<EventWaitlistEntry> all() {
        return entries;
    }

}

package org.badlion.titans.cosmetics;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Plans bounded requests from the connection's player list on the game thread. */
public final class PlayerProfilePoll {
    private static final long REFRESH = Duration.ofSeconds(30).toNanos();
    private static final long NEARBY_REFRESH = Duration.ofSeconds(5).toNanos();
    private static final long BATCH_INTERVAL = Duration.ofSeconds(1).toNanos();
    private static final int BATCH_SIZE = 128;

    private final Set<UUID> roster = new LinkedHashSet<>();
    private final Map<UUID, Long> lastRequest = new HashMap<>();
    private Long nextBatch;

    public boolean updateRoster(Set<UUID> players) {
        if (roster.equals(players)) return false;
        roster.clear();
        roster.addAll(players);
        lastRequest.keySet().retainAll(roster);
        return true;
    }

    public boolean contains(UUID player) { return roster.contains(player); }

    public List<UUID> players() { return List.copyOf(roster); }

    public List<UUID> activeFrom(Collection<UUID> players) {
        return players.stream().filter(roster::contains).toList();
    }

    public List<UUID> takeDue(long now) { return takeDue(now, Set.of()); }

    public List<UUID> takeDue(long now, Collection<UUID> nearby) {
        if (nextBatch != null && now - nextBatch < 0) return List.of();
        Set<UUID> due = new LinkedHashSet<>(BATCH_SIZE);
        for (UUID id : nearby) {
            Long checked = lastRequest.get(id);
            if (roster.contains(id) && (checked == null || now - checked >= NEARBY_REFRESH)) due.add(id);
            if (due.size() == BATCH_SIZE) break;
        }
        for (UUID id : roster) {
            if (due.size() == BATCH_SIZE) break;
            if (!lastRequest.containsKey(id)) due.add(id);
        }
        if (due.size() < BATCH_SIZE) {
            for (UUID id : roster) {
                Long checked = lastRequest.get(id);
                if (checked != null && now - checked >= REFRESH) due.add(id);
                if (due.size() == BATCH_SIZE) break;
            }
        }
        if (!due.isEmpty()) {
            nextBatch = now + BATCH_INTERVAL;
            for (UUID id : due) lastRequest.put(id, now);
        }
        return List.copyOf(due);
    }

    public void retry(Collection<UUID> failed) { lastRequest.keySet().removeAll(failed); }
}

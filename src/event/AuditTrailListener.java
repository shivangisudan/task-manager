package event;

import java.util.EnumMap;
import java.util.Map;

/** Keeps a count of each event type, like an audit trail. */
public final class AuditTrailListener implements TaskEventListener {

    private final Map<TaskEvent.Type, Integer> counts = new EnumMap<>(TaskEvent.Type.class);

    @Override
    public void onEvent(TaskEvent event) {
        counts.merge(event.getType(), 1, Integer::sum);
    }

    public int count(TaskEvent.Type type) {
        return counts.getOrDefault(type, 0);
    }

    public Map<TaskEvent.Type, Integer> getCounts() {
        return Map.copyOf(counts);
    }

    @Override
    public String toString() {
        return "AuditTrail" + counts;
    }
}

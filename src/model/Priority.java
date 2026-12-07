package model;

/** Task priority levels. */
public enum Priority {
    LOW, MEDIUM, HIGH;

    /** Parses a case-insensitive priority string, or null when blank/unmatched. */
    public static Priority parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Priority.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

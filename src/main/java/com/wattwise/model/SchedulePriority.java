package com.wattwise.model;

/**
 * Scheduling priority tiers for household appliances.
 */
public enum SchedulePriority {
    HIGH(1, "High"),
    MEDIUM(2, "Medium"),
    LOW(3, "Low");

    private final int rank;
    private final String label;

    SchedulePriority(int rank, String label) {
        this.rank = rank;
        this.label = label;
    }

    public int rank() {
        return rank;
    }

    public String label() {
        return label;
    }

    /**
     * Parses a priority string (case-insensitive) into a {@link SchedulePriority}.
     *
     * @param raw priority name such as {@code HIGH}, {@code MEDIUM}, or {@code LOW}
     * @return matching priority tier
     * @throws IllegalArgumentException if the priority is null or unrecognized
     */
    public static SchedulePriority fromString(String raw) {
        String normalized = raw == null ? "" : raw.trim().toUpperCase();
        return switch (normalized) {
            case "HIGH" -> HIGH;
            case "MEDIUM" -> MEDIUM;
            case "LOW" -> LOW;
            default -> throw new IllegalArgumentException(
                    "Invalid scheduling priority '" + raw + "'. Allowed values are HIGH, MEDIUM, or LOW.");
        };
    }
}

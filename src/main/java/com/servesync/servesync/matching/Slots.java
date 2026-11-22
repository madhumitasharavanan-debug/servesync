package com.servesync.servesync.matching;

import java.time.LocalTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Preferred-time slots and the time by which a job in that slot should be finished. */
public final class Slots {
    public static final List<String> ALL = List.of("MORNING", "AFTERNOON", "EVENING");
    private Slots() {}

    public static LocalTime end(String slot) {
        return switch (slot.toUpperCase()) {
            case "MORNING" -> LocalTime.of(12, 0);
            case "AFTERNOON" -> LocalTime.of(16, 0);
            default -> LocalTime.of(20, 0);
        };
    }

    /** Validates and normalises a comma-separated slot list (blank = all slots). */
    public static String normalize(String csv) {
        if (csv == null || csv.isBlank()) return String.join(",", ALL);
        List<String> out = new ArrayList<>();
        for (String p : csv.split(",")) {
            String s = p.trim().toUpperCase();
            if (s.isEmpty()) continue;
            if (!ALL.contains(s)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown time slot: " + s);
            if (!out.contains(s)) out.add(s);
        }
        if (out.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select at least one availability slot");
        return String.join(",", out);
    }
}

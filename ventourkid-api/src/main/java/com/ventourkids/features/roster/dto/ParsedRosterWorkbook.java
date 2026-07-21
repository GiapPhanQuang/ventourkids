package com.ventourkids.features.roster.dto;

import java.util.List;

/**
 * Parsed roster upload containing students and optional accompanying adults.
 */
public record ParsedRosterWorkbook(
        List<RosterRow> students,
        List<AccompanyingRow> accompanying) {
    public ParsedRosterWorkbook {
        students = students == null ? List.of() : List.copyOf(students);
        accompanying = accompanying == null ? List.of() : List.copyOf(accompanying);
    }

    public int totalRows() {
        return students.size() + accompanying.size();
    }
}

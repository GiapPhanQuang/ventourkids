package com.ventourkids.features.roster.dto;

import java.util.List;

/**
 * Parsed roster upload: students, accompanying adults, optional class→bus map sheet.
 */
public record ParsedRosterWorkbook(
        List<RosterRow> students,
        List<AccompanyingRow> accompanying,
        List<ClassVehicleMapRow> classVehicleMappings) {
    public ParsedRosterWorkbook {
        students = students == null ? List.of() : List.copyOf(students);
        accompanying = accompanying == null ? List.of() : List.copyOf(accompanying);
        classVehicleMappings = classVehicleMappings == null ? List.of() : List.copyOf(classVehicleMappings);
    }

    public ParsedRosterWorkbook(List<RosterRow> students, List<AccompanyingRow> accompanying) {
        this(students, accompanying, List.of());
    }

    public int totalRows() {
        return students.size() + accompanying.size();
    }

    /** One row from a school “phân công xe” sheet: classes → bus label. */
    public record ClassVehicleMapRow(String classNames, String vehicleLabel, String vehicleType) {
    }
}

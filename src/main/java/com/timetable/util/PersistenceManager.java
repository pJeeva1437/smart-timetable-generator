package com.timetable.util;

import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Department;
import com.timetable.model.Holiday;
import com.timetable.model.SchoolLevel;
import com.timetable.model.Section;
import com.timetable.model.Subject;
import com.timetable.model.SubjectType;
import com.timetable.model.SubstitutionOverride;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;
import com.timetable.model.TimetableSlot;
import com.timetable.model.WeekParity;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Persists all application data (config JSON + CSV files for teachers, subjects, sections,
 * holidays, substitution overrides, and generated Week A/Week B timetables) under data/.
 */
public class PersistenceManager {
    private static final String DEFAULT_DIR = "data";

    private final File dataDir;

    public PersistenceManager() {
        this(DEFAULT_DIR);
    }

    public PersistenceManager(String dirPath) {
        this.dataDir = new File(dirPath);
    }

    public boolean hasSavedData() {
        return new File(dataDir, "teachers.csv").exists()
                && new File(dataDir, "subjects.csv").exists()
                && new File(dataDir, "sections.csv").exists();
    }

    public void saveAll(DataStore store) throws IOException {
        if (!dataDir.exists() && !dataDir.mkdirs()) {
            throw new IOException("Could not create data directory: " + dataDir.getAbsolutePath());
        }
        saveConfigJson(store.getConfig(), new File(dataDir, "config.json"));
        saveTeachers(store, new File(dataDir, "teachers.csv"));
        saveSubjects(store, new File(dataDir, "subjects.csv"));
        saveSections(store, new File(dataDir, "sections.csv"));
        saveHolidays(store, new File(dataDir, "holidays.csv"));
        saveSubstitutions(store, new File(dataDir, "substitutions.csv"));
        saveTimetableGrid(store, WeekParity.WEEK_A, new File(dataDir, "timetable_weekA.csv"));
        saveTimetableGrid(store, WeekParity.WEEK_B, new File(dataDir, "timetable_weekB.csv"));
    }

    public void loadAll(DataStore store) throws IOException {
        File cfgFile = new File(dataDir, "config.json");
        if (cfgFile.exists()) {
            store.setConfig(loadConfigJson(cfgFile));
        }

        File teachersFile = new File(dataDir, "teachers.csv");
        if (teachersFile.exists()) {
            store.setTeachers(loadTeachers(teachersFile));
        }

        File subjectsFile = new File(dataDir, "subjects.csv");
        if (subjectsFile.exists()) {
            store.setSubjects(loadSubjects(subjectsFile));
        }

        File sectionsFile = new File(dataDir, "sections.csv");
        if (sectionsFile.exists()) {
            store.setSections(loadSections(sectionsFile, store.getConfig()));
        }

        File holidaysFile = new File(dataDir, "holidays.csv");
        store.getHolidays().clear();
        if (holidaysFile.exists()) {
            store.getHolidays().addAll(loadHolidays(holidaysFile));
        }

        File subsFile = new File(dataDir, "substitutions.csv");
        store.getSubstitutionOverrides().clear();
        if (subsFile.exists()) {
            store.getSubstitutionOverrides().addAll(loadSubstitutions(subsFile));
        }

        File gridAFile = new File(dataDir, "timetable_weekA.csv");
        if (gridAFile.exists()) {
            loadTimetableGrid(store, WeekParity.WEEK_A, gridAFile);
        }

        File gridBFile = new File(dataDir, "timetable_weekB.csv");
        if (gridBFile.exists()) {
            loadTimetableGrid(store, WeekParity.WEEK_B, gridBFile);
        }
        store.syncArrays();
    }

    private void saveConfigJson(TimetableConfig cfg, File file) throws IOException {
        String json = "{\n"
                + "  \"workingDays\": " + cfg.getWorkingDays() + ",\n"
                + "  \"teachingPeriodsPerDay\": " + cfg.getTeachingPeriodsPerDay() + ",\n"
                + "  \"dayStartTime\": \"" + cfg.getDayStartTime() + "\",\n"
                + "  \"periodLengthMinutes\": " + cfg.getPeriodLengthMinutes() + ",\n"
                + "  \"breakAfterTeachingPeriod\": " + cfg.getBreakAfterTeachingPeriod() + ",\n"
                + "  \"breakDurationMinutes\": " + cfg.getBreakDurationMinutes() + ",\n"
                + "  \"lunchAfterTeachingPeriod\": " + cfg.getLunchAfterTeachingPeriod() + ",\n"
                + "  \"lunchDurationMinutes\": " + cfg.getLunchDurationMinutes() + ",\n"
                + "  \"morningPeriodCutoff\": " + cfg.getMorningPeriodCutoff() + ",\n"
                + "  \"alternatingWeeksEnabled\": " + cfg.isAlternatingWeeksEnabled() + ",\n"
                + "  \"semesterStartDate\": \"" + cfg.getSemesterStartDate() + "\"\n"
                + "}\n";
        Files.writeString(file.toPath(), json, StandardCharsets.UTF_8);
    }

    private TimetableConfig loadConfigJson(File file) throws IOException {
        String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        TimetableConfig cfg = new TimetableConfig();
        // OOP CONCEPT: Wrapper class Integer.parseInt parsing configuration numbers
        cfg.setWorkingDays(extractJsonInt(content, "workingDays", 6));
        cfg.setTeachingPeriodsPerDay(extractJsonInt(content, "teachingPeriodsPerDay", 6));
        try {
            cfg.setDayStartTime(LocalTime.parse(extractJsonString(content, "dayStartTime", "09:30")));
        } catch (Exception ignored) {
            cfg.setDayStartTime(LocalTime.of(9, 30));
        }
        cfg.setPeriodLengthMinutes(extractJsonInt(content, "periodLengthMinutes", 60));
        cfg.setBreakAfterTeachingPeriod(extractJsonInt(content, "breakAfterTeachingPeriod", 2));
        cfg.setBreakDurationMinutes(extractJsonInt(content, "breakDurationMinutes", 20));
        cfg.setLunchAfterTeachingPeriod(extractJsonInt(content, "lunchAfterTeachingPeriod", 4));
        cfg.setLunchDurationMinutes(extractJsonInt(content, "lunchDurationMinutes", 40));
        cfg.setMorningPeriodCutoff(extractJsonInt(content, "morningPeriodCutoff", 3));
        cfg.setAlternatingWeeksEnabled(extractJsonBoolean(content, "alternatingWeeksEnabled", false));
        String dateStr = extractJsonString(content, "semesterStartDate", "2026-01-05");
        try {
            cfg.setSemesterStartDate(LocalDate.parse(dateStr));
        } catch (Exception ignored) {
            cfg.setSemesterStartDate(LocalDate.of(2026, 1, 5));
        }
        return cfg;
    }

    private int extractJsonInt(String json, String key, int fallback) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+)").matcher(json);
        if (m.find()) {
            return Integer.parseInt(m.group(1));
        }
        return fallback;
    }

    private boolean extractJsonBoolean(String json, String key, boolean fallback) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(true|false)").matcher(json);
        if (m.find()) {
            return Boolean.parseBoolean(m.group(1));
        }
        return fallback;
    }

    private String extractJsonString(String json, String key, String fallback) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : fallback;
    }

    private void saveTeachers(DataStore store, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("id,name,department,maxPeriodsPerDay,teachableSubjects,unavailableSlots");
            for (Teacher t : store.getTeachersArray()) {
                String subjectsJoined = String.join(";", t.getTeachableSubjectsArray());
                StringBuilder unavail = new StringBuilder();
                boolean[][] grid = t.getUnavailableSlots();
                for (int d = 0; d < grid.length; d++) {
                    for (int p = 0; p < grid[d].length; p++) {
                        if (grid[d][p]) {
                            if (!unavail.isEmpty()) {
                                unavail.append(";");
                            }
                            unavail.append(d).append(":").append(p);
                        }
                    }
                }
                out.println(csv(t.getId()) + "," + csv(t.getName()) + "," + csv(t.getDepartment().name())
                        + "," + t.getMaxPeriodsPerDay() + "," + csv(subjectsJoined) + "," + csv(unavail.toString()));
            }
        }
    }

    private List<Teacher> loadTeachers(File file) throws IOException {
        List<Teacher> list = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            String line = br.readLine(); // header
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = parseCsvLine(line);
                if (cols.size() < 4) {
                    continue;
                }
                String id = cols.get(0);
                String name = cols.get(1);
                Department dept = Department.fromString(cols.get(2));
                int maxPerDay = Integer.parseInt(cols.get(3).trim());
                List<String> teachable = new ArrayList<>();
                if (cols.size() > 4 && !cols.get(4).isBlank()) {
                    for (String s : cols.get(4).split(";")) {
                        if (!s.isBlank()) {
                            teachable.add(s.trim());
                        }
                    }
                }
                Teacher teacher = new Teacher(id, name, dept, maxPerDay, teachable);
                if (cols.size() > 5 && !cols.get(5).isBlank()) {
                    for (String token : cols.get(5).split(";")) {
                        String[] parts = token.split(":");
                        if (parts.length == 2) {
                            int d = Integer.parseInt(parts[0].trim());
                            int p = Integer.parseInt(parts[1].trim());
                            teacher.setUnavailable(d, p, true);
                        }
                    }
                }
                list.add(teacher);
            }
        }
        return list;
    }

    private void saveSubjects(DataStore store, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("code,name,type,department,baseWeeklyPeriods,keySubject,weekParity");
            for (Subject s : store.getSubjectsArray()) {
                out.println(csv(s.getCode()) + "," + csv(s.getName()) + "," + csv(s.getType().name())
                        + "," + csv(s.getDepartment().name()) + "," + s.getBaseWeeklyPeriods()
                        + "," + s.isKeySubject() + "," + csv(s.getWeekParity().name()));
            }
        }
    }

    private List<Subject> loadSubjects(File file) throws IOException {
        List<Subject> list = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            br.readLine(); // header
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = parseCsvLine(line);
                if (cols.size() < 6) {
                    continue;
                }
                String code = cols.get(0);
                String name = cols.get(1);
                SubjectType type = SubjectType.fromString(cols.get(2));
                Department dept = Department.fromString(cols.get(3));
                int basePeriods = Integer.parseInt(cols.get(4).trim());
                boolean key = Boolean.parseBoolean(cols.get(5).trim());
                WeekParity parity = cols.size() > 6 ? WeekParity.fromString(cols.get(6)) : WeekParity.EVERY_WEEK;
                list.add(Subject.create(code, name, type, dept, basePeriods, key, parity));
            }
        }
        return list;
    }

    private void saveSections(DataStore store, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("id,level,year,sectionName,standardLabel,assignments,periodOverrides");
            for (Section sec : store.getSectionsArray()) {
                StringBuilder assign = new StringBuilder();
                for (Map.Entry<String, String> entry : sec.getSubjectTeacherMap().entrySet()) {
                    if (!assign.isEmpty()) {
                        assign.append(";");
                    }
                    assign.append(entry.getKey()).append("=").append(entry.getValue());
                }
                StringBuilder overrides = new StringBuilder();
                for (Map.Entry<String, Integer> entry : sec.getSubjectPeriodsOverrideMap().entrySet()) {
                    if (!overrides.isEmpty()) {
                        overrides.append(";");
                    }
                    overrides.append(entry.getKey()).append("=").append(entry.getValue());
                }
                out.println(csv(sec.getId()) + "," + csv(sec.getLevel().name()) + "," + sec.getYear()
                        + "," + csv(sec.getSectionName()) + "," + csv(sec.getStandardLabel())
                        + "," + csv(assign.toString()) + "," + csv(overrides.toString()));
            }
        }
    }

    private List<Section> loadSections(File file, TimetableConfig config) throws IOException {
        List<Section> list = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            String header = br.readLine(); // header
            boolean hasStdCol = header != null && header.contains("standardLabel");
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = parseCsvLine(line);
                if (cols.size() < 4) {
                    continue;
                }
                String id = cols.get(0);
                SchoolLevel level = SchoolLevel.fromString(cols.get(1));
                int year = Integer.parseInt(cols.get(2).trim());
                String secName = cols.get(3);
                String stdLabel = (hasStdCol && cols.size() > 4) ? cols.get(4) : "";
                Section sec = new Section(id, level, year, secName, stdLabel);
                sec.initEmptyGrids(config.getWorkingDays(), config.getPeriodsPerDay(),
                        config.getBreakPeriodIndex(), config.getLunchPeriodIndex());
                int assignIdx = hasStdCol ? 5 : 4;
                if (cols.size() > assignIdx && !cols.get(assignIdx).isBlank()) {
                    Map<String, String> map = new LinkedHashMap<>();
                    for (String pair : cols.get(assignIdx).split(";")) {
                        String[] kv = pair.split("=", -1);
                        if (kv.length >= 1 && !kv[0].isBlank()) {
                            map.put(kv[0].trim(), kv.length > 1 ? kv[1].trim() : "");
                        }
                    }
                    sec.setSubjectTeacherMap(map);
                }
                int ovIdx = hasStdCol ? 6 : -1;
                if (ovIdx > 0 && cols.size() > ovIdx && !cols.get(ovIdx).isBlank()) {
                    Map<String, Integer> ovMap = new LinkedHashMap<>();
                    for (String pair : cols.get(ovIdx).split(";")) {
                        String[] kv = pair.split("=", -1);
                        if (kv.length == 2 && !kv[0].isBlank()) {
                            ovMap.put(kv[0].trim(), Integer.parseInt(kv[1].trim()));
                        }
                    }
                    sec.setSubjectPeriodsOverrideMap(ovMap);
                }
                list.add(sec);
            }
        }
        return list;
    }

    private void saveHolidays(DataStore store, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("date,description");
            for (Holiday h : store.getHolidays()) {
                out.println(csv(h.getDate().toString()) + "," + csv(h.getDescription()));
            }
        }
    }

    private List<Holiday> loadHolidays(File file) throws IOException {
        List<Holiday> list = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            br.readLine();
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = parseCsvLine(line);
                if (cols.size() >= 2) {
                    list.add(new Holiday(LocalDate.parse(cols.get(0).trim()), cols.get(1)));
                }
            }
        }
        return list;
    }

    private void saveSubstitutions(DataStore store, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("weekStartDate,day,periodIndex,sectionId,originalTeacherId,substituteTeacherId,reason");
            for (SubstitutionOverride sub : store.getSubstitutionOverrides()) {
                out.println(csv(sub.getWeekStartDate().toString()) + "," + csv(sub.getDay().name())
                        + "," + sub.getPeriodIndex() + "," + csv(sub.getSectionId())
                        + "," + csv(sub.getOriginalTeacherId()) + "," + csv(sub.getSubstituteTeacherId())
                        + "," + csv(sub.getReason()));
            }
        }
    }

    private List<SubstitutionOverride> loadSubstitutions(File file) throws IOException {
        List<SubstitutionOverride> list = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            br.readLine();
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = parseCsvLine(line);
                if (cols.size() >= 7) {
                    list.add(new SubstitutionOverride(
                            LocalDate.parse(cols.get(0).trim()),
                            Day.fromString(cols.get(1)),
                            Integer.parseInt(cols.get(2).trim()),
                            cols.get(3), cols.get(4), cols.get(5), cols.get(6)
                    ));
                }
            }
        }
        return list;
    }

    private void saveTimetableGrid(DataStore store, WeekParity parity, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("sectionId,dayIndex,periodIndex,slotKind,subjectCode,subjectName,subjectType,teacherId,teacherName,keySubject,labPart,weekParity");
            for (Section sec : store.getSectionsArray()) {
                TimetableSlot[][] grid = sec.getGrid(parity);
                if (grid == null) {
                    continue;
                }
                for (int d = 0; d < grid.length; d++) {
                    for (int p = 0; p < grid[d].length; p++) {
                        TimetableSlot slot = grid[d][p];
                        if (slot == null) {
                            continue;
                        }
                        out.println(csv(sec.getId()) + "," + d + "," + p + "," + csv(slot.getSlotKind().name())
                                + "," + csv(slot.getSubjectCode()) + "," + csv(slot.getSubjectName())
                                + "," + csv(slot.getSubjectType() != null ? slot.getSubjectType().name() : "")
                                + "," + csv(slot.getTeacherId()) + "," + csv(slot.getTeacherName())
                                + "," + slot.isKeySubject() + "," + slot.getLabPart()
                                + "," + csv(slot.getWeekParity().name()));
                    }
                }
            }
        }
    }

    private void loadTimetableGrid(DataStore store, WeekParity parity, File file) throws IOException {
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            br.readLine();
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = parseCsvLine(line);
                if (cols.size() < 12) {
                    continue;
                }
                Section sec = store.findSectionById(cols.get(0));
                if (sec == null) {
                    continue;
                }
                int d = Integer.parseInt(cols.get(1).trim());
                int p = Integer.parseInt(cols.get(2).trim());
                TimetableSlot[][] grid = sec.getGrid(parity);
                if (grid == null || d < 0 || d >= grid.length || p < 0 || p >= grid[d].length) {
                    continue;
                }
                Day day = Day.values()[d];
                TimetableSlot.SlotKind kind = TimetableSlot.SlotKind.valueOf(cols.get(3).trim());
                TimetableSlot slot = new TimetableSlot(day, p, sec.getId(), kind);
                slot.setSubjectCode(cols.get(4));
                slot.setSubjectName(cols.get(5));
                if (!cols.get(6).isBlank()) {
                    slot.setSubjectType(SubjectType.fromString(cols.get(6)));
                }
                slot.setTeacherId(cols.get(7));
                slot.setTeacherName(cols.get(8));
                slot.setKeySubject(Boolean.parseBoolean(cols.get(9).trim()));
                slot.setLabPart(Integer.parseInt(cols.get(10).trim()));
                slot.setWeekParity(WeekParity.fromString(cols.get(11)));
                grid[d][p] = slot;
            }
        }
    }

    private static String csv(String val) {
        if (val == null) {
            return "";
        }
        if (val.contains(",") || val.contains("\"") || val.contains("\n")) {
            return "\"" + val.replace("\"", "\"\"") + "\"";
        }
        return val;
    }

    private static List<String> parseCsvLine(String line) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else {
                if (ch == '"') {
                    inQuotes = true;
                } else if (ch == ',') {
                    result.add(current.toString());
                    current.setLength(0);
                } else {
                    current.append(ch);
                }
            }
        }
        result.add(current.toString());
        return result;
    }
}

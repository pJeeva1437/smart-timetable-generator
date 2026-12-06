package com.timetable.util;

import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Level;
import com.timetable.model.Slot;
import com.timetable.model.Subject;
import com.timetable.model.SubjectType;
import com.timetable.model.Teacher;
import com.timetable.model.TeacherSubject;
import com.timetable.model.TimetableConfig;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Persists application data under data/:
 * config.json, teachers.csv, subjects.csv, classes.csv, timetable.csv.
 */
public class PersistenceManager {
    private final File dataDir;

    public PersistenceManager() {
        this("data");
    }

    public PersistenceManager(String dirPath) {
        this.dataDir = new File(dirPath);
    }

    public boolean hasSavedData() {
        return new File(dataDir, "teachers.csv").exists()
                && new File(dataDir, "subjects.csv").exists()
                && new File(dataDir, "classes.csv").exists();
    }

    public void saveAll(DataStore store) throws IOException {
        if (!dataDir.exists() && !dataDir.mkdirs()) {
            throw new IOException("Could not create data directory: " + dataDir.getAbsolutePath());
        }
        saveConfigJson(store.getConfig(), new File(dataDir, "config.json"));
        saveTeachers(store, new File(dataDir, "teachers.csv"));
        saveSubjects(store, new File(dataDir, "subjects.csv"));
        saveClasses(store, new File(dataDir, "classes.csv"));
        saveTimetableGrid(store, new File(dataDir, "timetable.csv"));
    }

    public void loadAll(DataStore store) throws IOException {
        File cfgFile = new File(dataDir, "config.json");
        if (cfgFile.exists()) {
            store.setConfig(loadConfigJson(cfgFile));
        }

        File subjectsFile = new File(dataDir, "subjects.csv");
        if (subjectsFile.exists()) {
            store.setSubjects(loadSubjects(subjectsFile));
        }

        File teachersFile = new File(dataDir, "teachers.csv");
        if (teachersFile.exists()) {
            store.setTeachers(loadTeachers(store, teachersFile));
        }

        File classesFile = new File(dataDir, "classes.csv");
        if (classesFile.exists()) {
            store.setClasses(loadClasses(classesFile, store.getConfig()));
        }

        File gridFile = new File(dataDir, "timetable.csv");
        if (gridFile.exists()) {
            loadTimetableGrid(store, gridFile);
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
                + "  \"morningPeriodCutoff\": " + cfg.getMorningPeriodCutoff() + "\n"
                + "}\n";
        Files.writeString(file.toPath(), json, StandardCharsets.UTF_8);
    }

    private TimetableConfig loadConfigJson(File file) throws IOException {
        String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        TimetableConfig cfg = new TimetableConfig();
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
        return cfg;
    }

    private int extractJsonInt(String json, String key, int fallback) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+)").matcher(json);
        if (m.find()) {
            return Integer.parseInt(m.group(1));
        }
        return fallback;
    }

    private String extractJsonString(String json, String key, String fallback) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : fallback;
    }

    private void saveTeachers(DataStore store, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("id,name,maxPeriodsPerDay,teachableSubjects,unavailableSlots");
            for (Teacher t : store.getTeachersArray()) {
                StringBuilder subjectsJoined = new StringBuilder();
                for (TeacherSubject ts : t.getTeacherSubjectsArray()) {
                    if (subjectsJoined.length() > 0) {
                        subjectsJoined.append(';');
                    }
                    String safeId = ts.getSubjectId().replace("|", "").replace(";", "").trim();
                    String safeName = ts.getSubjectName().replace("|", "/").replace(";", ",").trim();
                    subjectsJoined.append(safeId).append('|').append(safeName);
                }
                StringBuilder unavail = new StringBuilder();
                boolean[][] grid = t.getAvailableSlots();
                for (int d = 0; d < Teacher.MAX_DAYS; d++) {
                    for (int p = 0; p < Teacher.MAX_PERIODS; p++) {
                        if (!grid[d][p]) {
                            if (!unavail.isEmpty()) {
                                unavail.append(";");
                            }
                            unavail.append(d).append(":").append(p);
                        }
                    }
                }
                out.println(csv(t.getId()) + "," + csv(t.getName()) + "," + t.getMaxPeriodsPerDay()
                        + "," + csv(subjectsJoined.toString()) + "," + csv(unavail.toString()));
            }
        }
    }

    private List<Teacher> loadTeachers(DataStore store, File file) throws IOException {
        List<Teacher> list = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            br.readLine();
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = parseCsvLine(line);
                if (cols.size() < 3) {
                    continue;
                }
                String id = cols.get(0);
                String name = cols.get(1);
                int maxPerDay = Integer.parseInt(cols.get(2).trim());
                List<TeacherSubject> entries = new ArrayList<>();
                if (cols.size() > 3 && !cols.get(3).isBlank()) {
                    for (String raw : cols.get(3).split(";")) {
                        String token = raw.trim();
                        if (token.isEmpty()) {
                            continue;
                        }
                        int pipeIdx = token.indexOf('|');
                        if (pipeIdx > 0) {
                            String subId = token.substring(0, pipeIdx).trim().toUpperCase();
                            String subName = token.substring(pipeIdx + 1).trim();
                            if (!subId.isEmpty() && !subName.isEmpty()) {
                                entries.add(new TeacherSubject(subId, subName));
                                if (store.findSubjectByCode(subId) == null) {
                                    store.addOrUpdateSubject(Subject.create(subId, subName, SubjectType.NORMAL, 4));
                                }
                            }
                        } else {
                            // Backward compatibility for legacy CSV without Subject IDs
                            Subject byCode = store.findSubjectByCode(token);
                            if (byCode != null) {
                                entries.add(new TeacherSubject(byCode.getCode(), byCode.getName()));
                            } else {
                                Subject byName = findSubjectByName(store, token);
                                if (byName != null) {
                                    entries.add(new TeacherSubject(byName.getCode(), byName.getName()));
                                } else {
                                    String generatedId = generateLegacySubjectId(store, token);
                                    store.addOrUpdateSubject(Subject.create(generatedId, token, SubjectType.NORMAL, 4));
                                    entries.add(new TeacherSubject(generatedId, token));
                                }
                            }
                        }
                    }
                }
                Teacher teacher = Teacher.withSubjectEntries(id, name, maxPerDay, entries);
                if (cols.size() > 4 && !cols.get(4).isBlank()) {
                    for (String token : cols.get(4).split(";")) {
                        String[] parts = token.split(":");
                        if (parts.length == 2) {
                            int d = Integer.parseInt(parts[0].trim());
                            int p = Integer.parseInt(parts[1].trim());
                            teacher.setAvailable(d, p, false);
                        }
                    }
                }
                list.add(teacher);
            }
        }
        return list;
    }

    private Subject findSubjectByName(DataStore store, String name) {
        for (Subject s : store.getSubjects()) {
            if (s.getName().equalsIgnoreCase(name)) {
                return s;
            }
        }
        return null;
    }

    private String generateLegacySubjectId(DataStore store, String subjectName) {
        String letters = subjectName.replaceAll("[^A-Za-z]", "").toUpperCase();
        String prefix = letters.length() >= 3 ? letters.substring(0, 3) : (letters + "SUB").substring(0, 3);
        int num = 1;
        while (store.findSubjectByCode(prefix + num) != null) {
            num++;
        }
        return prefix + num;
    }

    private void saveSubjects(DataStore store, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("code,name,type,baseWeeklyPeriods");
            for (Subject s : store.getSubjectsArray()) {
                out.println(csv(s.getCode()) + "," + csv(s.getName()) + ","
                        + csv(s.getType().name()) + "," + s.getBaseWeeklyPeriods());
            }
        }
    }

    private List<Subject> loadSubjects(File file) throws IOException {
        List<Subject> list = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            br.readLine();
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = parseCsvLine(line);
                if (cols.size() < 4) {
                    continue;
                }
                String code = cols.get(0);
                String name = cols.get(1);
                SubjectType type = SubjectType.fromString(cols.get(2));
                int basePeriods = Integer.parseInt(cols.get(3).trim());
                list.add(Subject.create(code, name, type, basePeriods));
            }
        }
        return list;
    }

    private void saveClasses(DataStore store, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("id,level,year,sectionName,standardLabel,assignments,periodOverrides");
            for (ClassSection cls : store.getClassesArray()) {
                StringBuilder assign = new StringBuilder();
                for (Map.Entry<String, String> entry : cls.getSubjectTeacherMap().entrySet()) {
                    if (!assign.isEmpty()) {
                        assign.append(";");
                    }
                    assign.append(entry.getKey()).append("=").append(entry.getValue());
                }
                StringBuilder overrides = new StringBuilder();
                for (Map.Entry<String, Integer> entry : cls.getSubjectPeriodsOverrideMap().entrySet()) {
                    if (!overrides.isEmpty()) {
                        overrides.append(";");
                    }
                    overrides.append(entry.getKey()).append("=").append(entry.getValue());
                }
                out.println(csv(cls.getId()) + "," + csv(cls.getLevel().name()) + "," + cls.getYear()
                        + "," + csv(cls.getSectionName()) + "," + csv(cls.getStandardLabel())
                        + "," + csv(assign.toString()) + "," + csv(overrides.toString()));
            }
        }
    }

    private List<ClassSection> loadClasses(File file, TimetableConfig config) throws IOException {
        List<ClassSection> list = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            br.readLine();
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = parseCsvLine(line);
                if (cols.size() < 5) {
                    continue;
                }
                String id = cols.get(0);
                Level level = Level.fromString(cols.get(1));
                int year = Integer.parseInt(cols.get(2).trim());
                String secName = cols.get(3);
                String stdLabel = cols.get(4);
                ClassSection cls = new ClassSection(id, level, year, secName, stdLabel);
                cls.initEmptyGrid(config.getWorkingDays(), config.getPeriodsPerDay(),
                        config.getBreakPeriodIndex(), config.getLunchPeriodIndex());
                if (cols.size() > 5 && !cols.get(5).isBlank()) {
                    Map<String, String> map = new LinkedHashMap<>();
                    for (String pair : cols.get(5).split(";")) {
                        String[] kv = pair.split("=", -1);
                        if (kv.length >= 1 && !kv[0].isBlank()) {
                            map.put(kv[0].trim(), kv.length > 1 ? kv[1].trim() : "");
                        }
                    }
                    cls.setSubjectTeacherMap(map);
                }
                if (cols.size() > 6 && !cols.get(6).isBlank()) {
                    Map<String, Integer> ovMap = new LinkedHashMap<>();
                    for (String pair : cols.get(6).split(";")) {
                        String[] kv = pair.split("=", -1);
                        if (kv.length == 2 && !kv[0].isBlank()) {
                            ovMap.put(kv[0].trim(), Integer.parseInt(kv[1].trim()));
                        }
                    }
                    cls.setSubjectPeriodsOverrideMap(ovMap);
                }
                list.add(cls);
            }
        }
        return list;
    }

    private void saveTimetableGrid(DataStore store, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("classId,dayIndex,periodIndex,slotKind,subjectCode,subjectName,subjectType,teacherId,teacherName,labPart");
            for (ClassSection cls : store.getClassesArray()) {
                Slot[][] grid = cls.getTimetableGrid();
                if (grid == null) {
                    continue;
                }
                for (int d = 0; d < grid.length; d++) {
                    for (int p = 0; p < grid[d].length; p++) {
                        Slot slot = grid[d][p];
                        if (slot == null) {
                            continue;
                        }
                        out.println(csv(cls.getId()) + "," + d + "," + p + "," + csv(slot.getSlotKind().name())
                                + "," + csv(slot.getSubjectCode()) + "," + csv(slot.getSubjectName())
                                + "," + csv(slot.getSubjectType() != null ? slot.getSubjectType().name() : "")
                                + "," + csv(slot.getTeacherId()) + "," + csv(slot.getTeacherName())
                                + "," + slot.getLabPart());
                    }
                }
            }
        }
    }

    private void loadTimetableGrid(DataStore store, File file) throws IOException {
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            br.readLine();
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = parseCsvLine(line);
                if (cols.size() < 10) {
                    continue;
                }
                ClassSection cls = store.findClassById(cols.get(0));
                if (cls == null) {
                    continue;
                }
                int d = Integer.parseInt(cols.get(1).trim());
                int p = Integer.parseInt(cols.get(2).trim());
                Slot[][] grid = cls.getTimetableGrid();
                if (grid == null || d < 0 || d >= grid.length || p < 0 || p >= grid[d].length) {
                    continue;
                }
                Day day = Day.values()[d];
                Slot.SlotKind kind = Slot.SlotKind.valueOf(cols.get(3).trim());
                Slot slot = new Slot(day, p, cls.getId(), kind);
                slot.setSubjectCode(cols.get(4));
                slot.setSubjectName(cols.get(5));
                if (!cols.get(6).isBlank()) {
                    slot.setSubjectType(SubjectType.fromString(cols.get(6)));
                }
                slot.setTeacherId(cols.get(7));
                slot.setTeacherName(cols.get(8));
                slot.setLabPart(Integer.parseInt(cols.get(9).trim()));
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

package com.timetable;

import com.timetable.exceptions.ClassClashException;
import com.timetable.exceptions.OverloadedTeacherException;
import com.timetable.exceptions.SubjectValidationException;
import com.timetable.exceptions.TeacherClashException;
import com.timetable.exceptions.TeacherUnavailableException;
import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.KeySubject;
import com.timetable.model.LabSubject;
import com.timetable.model.Level;
import com.timetable.model.NormalSubject;
import com.timetable.model.Slot;
import com.timetable.model.Subject;
import com.timetable.model.SubjectType;
import com.timetable.model.Teacher;
import com.timetable.model.TeacherSubject;
import com.timetable.model.TimetableConfig;
import com.timetable.scheduler.AvailabilityReport;
import com.timetable.scheduler.ClashValidator;
import com.timetable.scheduler.ConstraintScheduler;
import com.timetable.scheduler.GenerationResult;
import com.timetable.scheduler.TimetableEditor;
import com.timetable.ui.MainFrame;
import com.timetable.util.ExportService;
import com.timetable.util.PersistenceManager;
import com.timetable.util.ReportGenerator;
import com.timetable.util.SampleDataFactory;
import com.timetable.util.ScheduleHelper;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Automated test suite proving:
 * - Real-time daily schedule calculations
 * - Polymorphic Subject hierarchy (Normal/Key/Lab) & Adjustable interface
 * - Custom exceptions (TeacherUnavailableException, TeacherClashException, ClassClashException, OverloadedTeacherException)
 * - Availability check catches the deliberately infeasible sample dataset
 * - Generated timetable has 0 unavailable assignments, 0 teacher/class clashes, exact period counts,
 *   key > normal periods, nothing in break/lunch, and 2-consecutive labs
 * - 6-step Swing UI walkthrough including Generate Timetable, Swap & Undo
 */
public class TimetableTests {
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=== Running Availability-Based Timetable Generator Tests ===");

        runTest("Daily Schedule Real Times (P1 09:30-10:30 .. P6 15:35-16:35)", TimetableTests::testDailyScheduleTimes);
        runTest("Polymorphic Subject Hierarchy (Normal/Key/Lab) & Adjustable", TimetableTests::testPolymorphismAndAdjustable);
        runTest("Enums (Day, Level, SubjectType) values() & valueOf()", TimetableTests::testEnums);
        runTest("TeacherUnavailableException & TeacherClashException", TimetableTests::testAvailabilityAndTeacherClashExceptions);
        runTest("ClassClashException (Break/Lunch/Occupied) & OverloadedTeacherException", TimetableTests::testClassClashAndOverloadExceptions);
        runTest("Availability Check Catches Deliberately Infeasible Dataset", TimetableTests::testInfeasibleDatasetCaught);
        runTest("Manual Swap Validation & Stack Undo", TimetableTests::testSwapAndUndo);
        runTest("Feasible Sample Data Generation Rules (10 teachers, 8 classes, 12 subjects)", TimetableTests::testFeasibleGenerationRules);
        runTest("Teacher-wise View, Summary, Persistence & CSV/TXT Export", TimetableTests::testTeacherViewPersistenceAndExport);
        runTest("Subject ID + Name Validation, Removal Guard & Persistence", TimetableTests::testSubjectIdValidationAndPersistence);
        runTest("Legacy teachers.csv Without Subject IDs Loads Cleanly", TimetableTests::testLegacyTeachersCsvWithoutSubjectIds);
        runTest("6-Step Swing UI Walkthrough & Generate Timetable", TimetableTests::testSixStepSwingUiWalkthrough);

        System.out.println("\n--------------------------------------------------");
        System.out.printf("Tests Passed: %d | Tests Failed: %d%n", passed, failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void runTest(String name, ThrowingRunnable test) {
        try {
            test.run();
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Throwable ex) {
            failed++;
            System.out.println("[FAIL] " + name + " -> " + ex.getMessage());
            ex.printStackTrace(System.out);
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + " | expected=" + expected + ", actual=" + actual);
        }
    }

    private static void testDailyScheduleTimes() {
        TimetableConfig cfg = new TimetableConfig();
        assertEquals(8, cfg.getPeriodsPerDay(), "Default day has 8 grid columns");
        assertEquals(6, cfg.getTeachingPeriodsPerDay(), "Default day has 6 teaching periods");
        assertEquals("P1 09:30-10:30", cfg.getPeriodHeader(0), "P1 time mismatch");
        assertEquals("P2 10:30-11:30", cfg.getPeriodHeader(1), "P2 time mismatch");
        assertEquals("BREAK 11:30-11:50", cfg.getPeriodHeader(2), "Break time mismatch");
        assertEquals("P3 11:50-12:50", cfg.getPeriodHeader(3), "P3 time mismatch");
        assertEquals("P4 12:50-13:50", cfg.getPeriodHeader(4), "P4 time mismatch");
        assertEquals("LUNCH 13:50-14:35", cfg.getPeriodHeader(5), "Lunch time mismatch");
        assertEquals("P5 14:35-15:35", cfg.getPeriodHeader(6), "P5 time mismatch");
        assertEquals("P6 15:35-16:35", cfg.getPeriodHeader(7), "P6 time mismatch");
    }

    private static void testPolymorphismAndAdjustable() {
        Subject normal = Subject.create("SOC104", "Social Studies", SubjectType.NORMAL, 4);
        Subject key = Subject.create("MAT101", "Mathematics", SubjectType.KEY, 4);
        Subject lab = Subject.create("CSL204", "Programming Lab", SubjectType.LAB, 2);

        assertTrue(normal instanceof NormalSubject, "Must be NormalSubject");
        assertTrue(key instanceof KeySubject, "Must be KeySubject");
        assertTrue(lab instanceof LabSubject, "Must be LabSubject");

        assertEquals(4, normal.getPeriodsPerWeek(), "Normal default = 4");
        assertEquals(6, key.getPeriodsPerWeek(), "Key default = 6");
        assertEquals(2, lab.getPeriodsPerWeek(), "Lab default = 2");
        assertEquals(2, lab.getBlockSize(), "Lab block size must be 2");
        assertTrue(key.getPeriodsPerWeek() > normal.getPeriodsPerWeek(), "Key subjects must have more periods than normal ones");

        key.increasePeriods(1);
        assertEquals(7, key.getPeriodsPerWeek(), "Adjustable.increasePeriods failed");
        key.decreasePeriods(2);
        assertEquals(5, key.getPeriodsPerWeek(), "Adjustable.decreasePeriods failed");
    }

    private static void testEnums() {
        assertEquals(6, Day.values().length, "Day enum should have Mon-Sat");
        assertEquals(Day.FRIDAY, Day.valueOf("FRIDAY"), "Day.valueOf failed");
        assertEquals(Level.HIGH_SCHOOL, Level.valueOf("HIGH_SCHOOL"), "Level.valueOf failed");
        assertEquals(SubjectType.KEY, SubjectType.valueOf("KEY"), "SubjectType.valueOf failed");
    }

    private static void testAvailabilityAndTeacherClashExceptions() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        ClassSection clsA = store.findClassById("HS-10-A");
        ClassSection clsB = store.findClassById("HS-10-B");

        // T07 is unavailable at Mon P1 (0, 0)
        boolean unavailThrew = false;
        try {
            ClashValidator.validateSlotAssignment(store, store.findClassById("UG-1-A"), 0, 0, "T07", false);
        } catch (TeacherUnavailableException ex) {
            unavailThrew = true;
        } catch (Exception ex) {
            throw new AssertionError("Unexpected exception: " + ex);
        }
        assertTrue(unavailThrew, "Must throw TeacherUnavailableException when teacher is not available");

        // Place T01 in clsA at Mon P1 (0, 0) -> clsB at Mon P1 (0, 0) must throw TeacherClashException
        Slot slot = new Slot(Day.MONDAY, 0, clsA.getId(), Slot.SlotKind.REGULAR);
        slot.setSubjectCode("MAT101");
        slot.setTeacherId("T01");
        clsA.getTimetableGrid()[0][0] = slot;

        boolean clashThrew = false;
        try {
            ClashValidator.validateSlotAssignment(store, clsB, 0, 0, "T01", false);
        } catch (TeacherClashException ex) {
            clashThrew = true;
            assertEquals("T01", ex.getTeacherId(), "Teacher ID mismatch");
        } catch (Exception ex) {
            throw new AssertionError("Unexpected exception: " + ex);
        }
        assertTrue(clashThrew, "Must throw TeacherClashException on double-booked teacher");
    }

    private static void testClassClashAndOverloadExceptions() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        ClassSection clsA = store.findClassById("HS-10-A");
        ClassSection clsB = store.findClassById("HS-10-B");
        int breakIdx = store.getConfig().getBreakPeriodIndex();
        int lunchIdx = store.getConfig().getLunchPeriodIndex();

        for (int blocked : new int[]{breakIdx, lunchIdx}) {
            boolean threw = false;
            try {
                ClashValidator.validateSlotAssignment(store, clsA, 0, blocked, "T01", false);
            } catch (ClassClashException ex) {
                threw = true;
            } catch (Exception ex) {
                throw new AssertionError("Unexpected exception: " + ex);
            }
            assertTrue(threw, "Must throw ClassClashException on break/lunch slot " + blocked);
        }

        // Fill 5 teaching periods on Tuesday (day=1) for T01 (max=5)
        int[] teachingSlots = {0, 1, 3, 4, 6};
        for (int p : teachingSlots) {
            Slot s = new Slot(Day.TUESDAY, p, clsA.getId(), Slot.SlotKind.REGULAR);
            s.setSubjectCode("MAT101");
            s.setTeacherId("T01");
            clsA.getTimetableGrid()[1][p] = s;
        }
        boolean overloadThrew = false;
        try {
            ClashValidator.validateSlotAssignment(store, clsB, 1, 7, "T01", false);
        } catch (OverloadedTeacherException ex) {
            overloadThrew = true;
            assertEquals(6, ex.getCurrentLoad(), "Load must be 6");
        } catch (Exception ex) {
            throw new AssertionError("Unexpected exception: " + ex);
        }
        assertTrue(overloadThrew, "Must throw OverloadedTeacherException when exceeding maxPeriodsPerDay");
    }

    private static void testInfeasibleDatasetCaught() {
        DataStore infeasible = SampleDataFactory.createInfeasibleDataStore();
        AvailabilityReport report = new ConstraintScheduler().checkAvailability(infeasible);

        assertTrue(!report.isAllPassed(), "Infeasible dataset must fail Step 3 availability check");
        boolean caughtT01 = report.warnings.stream().anyMatch(w -> w.contains("T01") && w.contains("needs 18"));
        boolean caughtT06 = report.warnings.stream().anyMatch(w -> w.contains("T06") && w.contains("needs 22"));
        assertTrue(caughtT01, "Must detect T01 availability shortage: " + report.warnings);
        assertTrue(caughtT06, "Must detect T06 availability shortage: " + report.warnings);
    }

    private static void testSwapAndUndo() throws Exception {
        DataStore store = SampleDataFactory.createSampleDataStore();
        ClassSection clsA = store.findClassById("HS-10-A");
        ClassSection clsB = store.findClassById("HS-10-B");

        Slot s1 = new Slot(Day.MONDAY, 0, clsA.getId(), Slot.SlotKind.REGULAR);
        s1.setSubjectCode("MAT101");
        s1.setSubjectName("Mathematics");
        s1.setTeacherId("T01");
        clsA.getTimetableGrid()[0][0] = s1;

        // T01 unavailable on Sat P5 (5, 6) -> swapping into (5, 6) must throw TeacherUnavailableException
        boolean unavailThrew = false;
        TimetableEditor editor = new TimetableEditor();
        try {
            editor.swapSlots(store, clsA, 0, 0, 5, 6);
        } catch (TeacherUnavailableException ex) {
            unavailThrew = true;
        }
        assertTrue(unavailThrew, "Swap into teacher unavailable slot must throw TeacherUnavailableException");
        assertEquals(0, editor.getUndoCount(), "Failed swap must not push onto Stack");

        // Conflict with clsB at Mon P2 (0, 1)
        Slot conflict = new Slot(Day.MONDAY, 1, clsB.getId(), Slot.SlotKind.REGULAR);
        conflict.setSubjectCode("MAT101");
        conflict.setTeacherId("T01");
        clsB.getTimetableGrid()[0][1] = conflict;

        boolean clashThrew = false;
        try {
            editor.swapSlots(store, clsA, 0, 0, 0, 1);
        } catch (TeacherClashException ex) {
            clashThrew = true;
        }
        assertTrue(clashThrew, "Swap causing teacher clash must throw TeacherClashException");

        // Valid swap (0, 0) <-> (0, 3)
        editor.swapSlots(store, clsA, 0, 0, 0, 3);
        assertEquals(1, editor.getUndoCount(), "Valid swap must push to Undo Stack");
        assertEquals("MAT101", clsA.getTimetableGrid()[0][3].getSubjectCode(), "MAT101 moved to P3");
        assertEquals(Slot.SlotKind.FREE, clsA.getTimetableGrid()[0][0].getSlotKind(), "P1 is now FREE");

        editor.undoLastEdit(store);
        assertEquals(0, editor.getUndoCount(), "Undo must pop from Stack");
        assertEquals("MAT101", clsA.getTimetableGrid()[0][0].getSubjectCode(), "Undo must restore MAT101 to P1");
    }

    private static void testFeasibleGenerationRules() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        assertEquals(10, store.getTeachersArray().length, "Must have 10 teachers");
        assertEquals(8, store.getClassesArray().length, "Must have 8 classes");
        assertEquals(12, store.getSubjectsArray().length, "Must have 12 subjects");

        ConstraintScheduler scheduler = new ConstraintScheduler();
        AvailabilityReport avail = scheduler.checkAvailability(store);
        assertTrue(avail.isAllPassed(), "Feasible sample dataset must pass Step 3 check: " + avail.warnings);

        GenerationResult result = scheduler.generate(store, null);
        assertTrue(result.isSuccess(), "Generation must succeed: " + result.getUnmetConstraints());
        assertEquals(result.getTotalUnits(), result.getPlacedUnits(), "All blocks must be placed");

        TimetableConfig cfg = store.getConfig();
        int breakIdx = cfg.getBreakPeriodIndex();
        int lunchIdx = cfg.getLunchPeriodIndex();

        for (int d = 0; d < cfg.getWorkingDays(); d++) {
            for (int p = 0; p < cfg.getPeriodsPerDay(); p++) {
                Set<String> seenTeachers = new HashSet<>();
                for (ClassSection cls : store.getClassesArray()) {
                    Slot slot = cls.getTimetableGrid()[d][p];
                    if (p == breakIdx) {
                        assertEquals(Slot.SlotKind.BREAK, slot.getSlotKind(), "Break slot must stay BREAK");
                        assertTrue(!slot.isOccupiedTeachingSlot(), "Nothing scheduled in BREAK");
                    } else if (p == lunchIdx) {
                        assertEquals(Slot.SlotKind.LUNCH, slot.getSlotKind(), "Lunch slot must stay LUNCH");
                        assertTrue(!slot.isOccupiedTeachingSlot(), "Nothing scheduled in LUNCH");
                    }

                    if (slot.isOccupiedTeachingSlot()) {
                        String tid = slot.getTeacherId();
                        Teacher teacher = store.findTeacherById(tid);
                        assertTrue(teacher != null, "Teacher must exist: " + tid);
                        assertTrue(teacher.isAvailable(d, p),
                                "NEVER assign teacher " + tid + " when unavailable at D" + d + "P" + p);
                        assertTrue(!seenTeachers.contains(tid), "No teacher clash for " + tid + " at D" + d + "P" + p);
                        seenTeachers.add(tid);

                        if (slot.getLabPart() == 1) {
                            assertTrue(p + 1 < cfg.getPeriodsPerDay(), "Lab part 1 cannot be last period");
                            assertTrue(!cfg.isBreakOrLunch(p + 1), "Lab cannot span break/lunch");
                            Slot next = cls.getTimetableGrid()[d][p + 1];
                            assertEquals(2, next.getLabPart(), "Lab part 2 must follow Lab part 1 consecutively");
                            assertEquals(slot.getSubjectCode(), next.getSubjectCode(), "Consecutive lab parts must match");
                        }
                    }
                }
            }
            for (Teacher t : store.getTeachersArray()) {
                int load = ClashValidator.countTeacherPeriodsOnDay(store, t.getId(), d);
                assertTrue(load <= t.getMaxPeriodsPerDay(), "Teacher " + t.getId() + " exceeded maxPeriodsPerDay");
            }
        }

        // Exact period count per subject per class + <= 2 per day per subject
        for (ClassSection cls : store.getClassesArray()) {
            Map<String, Integer> placedCounts = new HashMap<>();
            for (int d = 0; d < cfg.getWorkingDays(); d++) {
                Map<String, Integer> dayCounts = new HashMap<>();
                boolean sawFree = false;
                for (int p = 0; p < cfg.getPeriodsPerDay(); p++) {
                    Slot slot = cls.getTimetableGrid()[d][p];
                    if (slot.isBreakOrLunch()) {
                        continue;
                    }
                    if (slot.isOccupiedTeachingSlot()) {
                        assertTrue(!sawFree, "Free periods must come at the end of the day (no gap before D" + d + "P" + p + " in " + cls.getId() + ")");
                        String code = slot.getSubjectCode();
                        placedCounts.put(code, placedCounts.getOrDefault(code, 0) + 1);
                        int dc = dayCounts.getOrDefault(code, 0) + 1;
                        dayCounts.put(code, dc);
                        assertTrue(dc <= 2, "Subject " + code + " > 2 periods on day " + d + " in " + cls.getId());
                    } else {
                        sawFree = true;
                    }
                }
            }
            for (String code : cls.getSubjectCodeArray()) {
                Subject sub = store.findSubjectByCode(code);
                assertEquals(cls.getRequiredPeriods(sub), placedCounts.getOrDefault(code, 0),
                        "Exact period count mismatch for " + cls.getId() + " " + code);
            }
        }
    }

    private static void testTeacherViewPersistenceAndExport() throws Exception {
        DataStore store = SampleDataFactory.createSampleDataStore();
        new ConstraintScheduler().generate(store, null);

        Teacher t01 = store.findTeacherById("T01");
        String[][] tGrid = ScheduleHelper.buildTeacherScheduleGrid(store, t01);
        boolean foundStandard = false;
        boolean foundFree = false;
        boolean foundNotAvail = false;
        for (int d = 0; d < tGrid.length; d++) {
            for (int p = 0; p < tGrid[d].length; p++) {
                if (tGrid[d][p].contains("10th Std") && tGrid[d][p].contains("Mathematics")) {
                    foundStandard = true;
                }
                if ("FREE".equals(tGrid[d][p])) {
                    foundFree = true;
                }
                if ("NOT AVAILABLE".equals(tGrid[d][p])) {
                    foundNotAvail = true;
                }
            }
        }
        assertTrue(foundStandard, "Teacher grid must show Standard & Subject");
        assertTrue(foundFree, "Teacher grid must show FREE slots");
        assertTrue(foundNotAvail, "Teacher grid must show NOT AVAILABLE slots");

        List<ScheduleHelper.TeacherSummaryRow> summary = ScheduleHelper.buildTeacherSummary(store, t01);
        assertEquals(3, summary.size(), "T01 teaches 3 standards/classes");

        ReportGenerator.UtilizationReport report = ReportGenerator.generateReport(store);
        assertTrue(report.totalWeeklyHours > 0, "Report total hours > 0");
        assertTrue(report.unassignedItems.isEmpty(), "All sample classes assigned and placed");

        File tempDir = Files.createTempDirectory("timetable_avail_test_").toFile();
        PersistenceManager pm = new PersistenceManager(tempDir.getAbsolutePath());
        pm.saveAll(store);

        DataStore reloaded = new DataStore();
        pm.loadAll(reloaded);
        assertEquals(10, reloaded.getTeachersArray().length, "Reloaded teachers = 10");
        assertEquals(8, reloaded.getClassesArray().length, "Reloaded classes = 8");
        assertEquals("P1 09:30-10:30", reloaded.getConfig().getPeriodHeader(0), "Reloaded period time mismatch");

        File clsCsv = new File(tempDir, "class.csv");
        File tCsv = new File(tempDir, "teacher.csv");
        File txtFile = new File(tempDir, "all.txt");
        ExportService.exportClassToCsv(reloaded, reloaded.findClassById("HS-10-A"), clsCsv);
        ExportService.exportTeacherToCsv(reloaded, reloaded.findTeacherById("T01"), tCsv);
        ExportService.exportAllToText(reloaded, txtFile);

        String clsCsvStr = Files.readString(clsCsv.toPath(), StandardCharsets.UTF_8);
        String tCsvStr = Files.readString(tCsv.toPath(), StandardCharsets.UTF_8);
        String txtStr = Files.readString(txtFile.toPath(), StandardCharsets.UTF_8);
        assertTrue(clsCsvStr.contains("P1 09:30-10:30") && clsCsvStr.contains("BREAK 11:30-11:50"), "Class CSV must include times");
        assertTrue(clsCsvStr.contains("MAT101"), "Class CSV must include Subject IDs");
        assertTrue(tCsvStr.contains("10th Std") && tCsvStr.contains("MAT101") && tCsvStr.contains("LUNCH 13:50-14:35"), "Teacher CSV must include standards, subject IDs, and times");
        assertTrue(txtStr.contains("P1 09:30-10:30") && txtStr.contains("10th Std B") && txtStr.contains("MAT101"), "Printable TXT must include times, subject IDs, and standards");
    }

    private static void testSubjectIdValidationAndPersistence() throws Exception {
        DataStore store = SampleDataFactory.createSampleDataStore();

        List<TeacherSubject> current = new java.util.ArrayList<>();
        TeacherSubject s1 = store.validateAndPrepareTeacherSubject("MAT501", "Discrete Math", current);
        current.add(s1);
        store.addOrUpdateSubject(Subject.create(s1.getSubjectId(), s1.getSubjectName(), SubjectType.NORMAL, 4));
        TeacherSubject s2 = store.validateAndPrepareTeacherSubject("CS502", "Compiler Design", current);
        current.add(s2);
        store.addOrUpdateSubject(Subject.create(s2.getSubjectId(), s2.getSubjectName(), SubjectType.NORMAL, 4));

        Teacher custom = Teacher.withSubjectEntries("T99", "Prof. Custom", 5, current);
        store.addOrUpdateTeacher(custom);

        // Save and reload
        File tempDir = Files.createTempDirectory("timetable_subjid_test_").toFile();
        PersistenceManager pm = new PersistenceManager(tempDir.getAbsolutePath());
        pm.saveAll(store);

        DataStore reloaded = new DataStore();
        pm.loadAll(reloaded);
        Teacher reloadedCustom = reloaded.findTeacherById("T99");
        assertTrue(reloadedCustom != null, "Custom teacher must reload");
        assertEquals(2, reloadedCustom.getTeacherSubjects().size(), "Custom teacher must keep 2 subjects");
        assertEquals("MAT501", reloadedCustom.getTeacherSubjects().get(0).getSubjectId(), "Subject ID 1 preserved");
        assertEquals("Discrete Math", reloadedCustom.getTeacherSubjects().get(0).getSubjectName(), "Subject Name 1 preserved");
        assertEquals("CS502", reloadedCustom.getTeacherSubjects().get(1).getSubjectId(), "Subject ID 2 preserved");

        // Reject duplicate Subject ID with different Subject Name
        boolean caughtConflict = false;
        try {
            reloaded.validateAndPrepareTeacherSubject("MAT501", "Linear Algebra", new java.util.ArrayList<>());
        } catch (SubjectValidationException ex) {
            caughtConflict = true;
        }
        assertTrue(caughtConflict, "Must reject duplicate Subject ID with a different Subject Name");

        // Allow same Subject ID + same Subject Name for another teacher
        TeacherSubject shared = reloaded.validateAndPrepareTeacherSubject("MAT501", "Discrete Math", new java.util.ArrayList<>());
        assertEquals("MAT501", shared.getSubjectId(), "Same ID + same Name must be allowed for another teacher");

        // Reject adding same subject twice to the same teacher
        boolean caughtDup = false;
        try {
            reloaded.validateAndPrepareTeacherSubject("MAT501", "Discrete Math", reloadedCustom.getTeacherSubjects());
        } catch (SubjectValidationException ex) {
            caughtDup = true;
        }
        assertTrue(caughtDup, "Must reject adding the same subject twice to the same teacher");

        // Reject blank values
        boolean caughtBlank = false;
        try {
            reloaded.validateAndPrepareTeacherSubject("", "Physics", new java.util.ArrayList<>());
        } catch (SubjectValidationException ex) {
            caughtBlank = true;
        }
        assertTrue(caughtBlank, "Must reject blank Subject ID");

        // Reject removing a subject already used by a class
        boolean caughtInUse = false;
        try {
            reloaded.validateTeacherSubjectRemoval("T01", "MAT101");
        } catch (SubjectValidationException ex) {
            caughtInUse = ex.getMessage().contains("10th Std A");
        }
        assertTrue(caughtInUse, "Must block removing a teacher's subject used in a class and name the class");
    }

    private static void testLegacyTeachersCsvWithoutSubjectIds() throws Exception {
        File tempDir = Files.createTempDirectory("timetable_legacy_csv_").toFile();
        File teachersCsv = new File(tempDir, "teachers.csv");
        String legacy = "id,name,maxPeriodsPerDay,teachableSubjects,unavailableSlots\n"
                + "T50,Legacy Teacher,5,Physics;Chemistry,\n";
        Files.writeString(teachersCsv.toPath(), legacy, StandardCharsets.UTF_8);

        DataStore store = new DataStore();
        PersistenceManager pm = new PersistenceManager(tempDir.getAbsolutePath());
        pm.loadAll(store);

        Teacher loaded = store.findTeacherById("T50");
        assertTrue(loaded != null, "Legacy teacher must load");
        assertEquals(2, loaded.getTeacherSubjects().size(), "Legacy teacher must get 2 auto-ID subjects");
        assertEquals("PHY1", loaded.getTeacherSubjects().get(0).getSubjectId(), "First legacy subject gets PHY1");
        assertEquals("Physics", loaded.getTeacherSubjects().get(0).getSubjectName(), "First legacy subject name preserved");
        assertEquals("CHE1", loaded.getTeacherSubjects().get(1).getSubjectId(), "Second legacy subject gets CHE1");
    }

    private static void testSixStepSwingUiWalkthrough() throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }
        DataStore store = SampleDataFactory.createSampleDataStore();
        File tempDir = Files.createTempDirectory("timetable_gui_6step_").toFile();
        PersistenceManager pm = new PersistenceManager(tempDir.getAbsolutePath());
        final MainFrame[] holder = new MainFrame[1];

        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame(store, pm);
            frame.setVisible(true);
            holder[0] = frame;
        });

        MainFrame frame = holder[0];
        try {
            JTabbedPane mainTabs = findComponent(frame, JTabbedPane.class, 0);
            assertTrue(mainTabs != null && mainTabs.getTabCount() == 6, "Must have exact 6 step tabs");
            assertEquals("1. Teachers & Availability", mainTabs.getTitleAt(0), "Step 1 tab mismatch");
            assertEquals("2. Classes", mainTabs.getTitleAt(1), "Step 2 tab mismatch");
            assertEquals("3. Check Availability", mainTabs.getTitleAt(2), "Step 3 tab mismatch");
            assertEquals("4. Generate", mainTabs.getTitleAt(3), "Step 4 tab mismatch");
            assertEquals("5. View & Adjust", mainTabs.getTitleAt(4), "Step 5 tab mismatch");
            assertEquals("6. Export", mainTabs.getTitleAt(5), "Step 6 tab mismatch");

            // Step 3: Check Availability
            SwingUtilities.invokeAndWait(() -> mainTabs.setSelectedIndex(2));
            assertTrue(hasLabelContaining((Container) mainTabs.getComponentAt(2), "ALL CHECKS PASSED"),
                    "Step 3 must show ALL CHECKS PASSED for feasible data");

            // Step 4: Generate
            SwingUtilities.invokeAndWait(() -> mainTabs.setSelectedIndex(3));
            JButton genBtn = findButton(frame, "Generate Timetable");
            assertTrue(genBtn != null, "Generate Timetable button must exist");
            SwingUtilities.invokeAndWait(genBtn::doClick);

            long deadline = System.currentTimeMillis() + 10_000;
            while (System.currentTimeMillis() < deadline) {
                final boolean[] done = new boolean[1];
                SwingUtilities.invokeAndWait(() -> done[0] = genBtn.isEnabled()
                        && hasLabelContaining((Container) mainTabs.getComponentAt(3), "Generated conflict-free timetable"));
                if (done[0]) {
                    break;
                }
                Thread.sleep(50);
            }
            final boolean[] ok = new boolean[1];
            SwingUtilities.invokeAndWait(() -> ok[0] = genBtn.isEnabled()
                    && hasLabelContaining((Container) mainTabs.getComponentAt(3), "Generated conflict-free timetable"));
            assertTrue(ok[0], "Generate Timetable button must complete cleanly");

            // Step 5: View & Adjust (Class-wise + Swap + Undo, then Teacher-wise)
            SwingUtilities.invokeAndWait(() -> mainTabs.setSelectedIndex(4));
            JTable classTable = findFirstTable((Container) mainTabs.getComponentAt(4));
            assertTrue(classTable != null && classTable.getColumnCount() == 9, "Class grid must have Day + 8 columns");
            assertEquals("P1 09:30-10:30", classTable.getColumnName(1), "Col 1 header must be P1 09:30-10:30");
            assertEquals("BREAK 11:30-11:50", classTable.getColumnName(3), "Col 3 header must be BREAK 11:30-11:50");
            assertEquals("LUNCH 13:50-14:35", classTable.getColumnName(6), "Col 6 header must be LUNCH 13:50-14:35");

            ClassSection hs8A = store.findClassById("HS-8-A");
            int[] swapPair = findValidUiSwapPair(store, hs8A);
            assertTrue(swapPair != null, "Must find a valid swap pair in HS-8-A");
            int r1 = swapPair[0], c1 = swapPair[1] + 1;
            int r2 = swapPair[2], c2 = swapPair[3] + 1;
            String origCode1 = hs8A.getTimetableGrid()[r1][c1 - 1].getSubjectCode();
            String origCode2 = hs8A.getTimetableGrid()[r2][c2 - 1].getSubjectCode();

            JButton swapBtn = findButton((Container) mainTabs.getComponentAt(4), "Select & Swap Two Slots");
            assertTrue(swapBtn != null, "Swap button must exist");
            SwingUtilities.invokeAndWait(() -> {
                swapBtn.doClick();
                Rectangle rect1 = classTable.getCellRect(r1, c1, false);
                classTable.dispatchEvent(new MouseEvent(classTable, MouseEvent.MOUSE_CLICKED,
                        System.currentTimeMillis(), 0, rect1.x + 5, rect1.y + 5, 1, false));
                Rectangle rect2 = classTable.getCellRect(r2, c2, false);
                classTable.dispatchEvent(new MouseEvent(classTable, MouseEvent.MOUSE_CLICKED,
                        System.currentTimeMillis(), 0, rect2.x + 5, rect2.y + 5, 1, false));
            });

            assertEquals(origCode2, hs8A.getTimetableGrid()[r1][c1 - 1].getSubjectCode(), "UI swap failed");
            JButton undoBtn = findButton((Container) mainTabs.getComponentAt(4), "Undo (1)");
            assertTrue(undoBtn != null && undoBtn.isEnabled(), "Undo (1) must be enabled");
            SwingUtilities.invokeAndWait(undoBtn::doClick);
            assertEquals(origCode1, hs8A.getTimetableGrid()[r1][c1 - 1].getSubjectCode(), "Undo failed");

            // Switch to Teacher-wise sub-tab inside Step 5
            JTabbedPane viewSubTabs = findComponent((Container) mainTabs.getComponentAt(4), JTabbedPane.class, 0);
            assertTrue(viewSubTabs != null, "Step 5 must contain Class-wise and Teacher-wise sub-tabs");
            SwingUtilities.invokeAndWait(() -> viewSubTabs.setSelectedIndex(1));
            @SuppressWarnings("unchecked")
            JComboBox<String> teacherCombo = findComboWithPrefix(mainTabs.getComponentAt(4), "T01");
            assertTrue(teacherCombo != null && teacherCombo.getItemCount() == 10, "Teacher dropdown must list 10 teachers");

            // Step 6: Export
            SwingUtilities.invokeAndWait(() -> mainTabs.setSelectedIndex(5));
        } finally {
            SwingUtilities.invokeAndWait(frame::dispose);
        }
    }

    private static int[] findValidUiSwapPair(DataStore store, ClassSection cls) {
        Slot[][] grid = cls.getTimetableGrid();
        for (int d1 = 0; d1 < grid.length; d1++) {
            for (int p1 = 0; p1 < grid[d1].length; p1++) {
                Slot s1 = grid[d1][p1];
                if (!s1.isOccupiedTeachingSlot() || s1.getLabPart() > 0) {
                    continue;
                }
                for (int d2 = 0; d2 < grid.length; d2++) {
                    for (int p2 = 0; p2 < grid[d2].length; p2++) {
                        if (d1 == d2 && p1 == p2) {
                            continue;
                        }
                        Slot s2 = grid[d2][p2];
                        if (s2.isBreakOrLunch() || s2.getLabPart() > 0) {
                            continue;
                        }
                        if (s1.getSubjectCode().equals(s2.getSubjectCode())) {
                            continue;
                        }
                        try {
                            ClashValidator.validateSwap(store, cls, d1, p1, d2, p2);
                            return new int[]{d1, p1, d2, p2};
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        }
        return null;
    }

    private static <T extends Component> T findComponent(Container root, Class<T> type, int skip) {
        int[] counter = {0};
        return findComponentRec(root, type, skip, counter);
    }

    private static <T extends Component> T findComponentRec(Container root, Class<T> type, int skip, int[] counter) {
        for (Component c : root.getComponents()) {
            if (type.isInstance(c)) {
                if (counter[0] == skip) {
                    return type.cast(c);
                }
                counter[0]++;
            }
            if (c instanceof Container child) {
                T found = findComponentRec(child, type, skip, counter);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @SuppressWarnings("rawtypes")
    private static JComboBox findComboWithPrefix(Component root, String prefix) {
        if (!(root instanceof Container container)) {
            return null;
        }
        for (Component c : container.getComponents()) {
            if (c instanceof JComboBox<?> combo && combo.getItemCount() > 0) {
                Object first = combo.getItemAt(0);
                if (first != null && first.toString().startsWith(prefix)) {
                    return combo;
                }
            }
            if (c instanceof Container child) {
                JComboBox found = findComboWithPrefix(child, prefix);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JTable findFirstTable(Container root) {
        for (Component c : root.getComponents()) {
            if (c instanceof JTable table && table.isShowing()) {
                return table;
            }
            if (c instanceof Container child) {
                JTable found = findFirstTable(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JButton findButton(Container root, String text) {
        for (Component c : root.getComponents()) {
            if (c instanceof JButton b && text.equals(b.getText())) {
                return b;
            }
            if (c instanceof Container child) {
                JButton found = findButton(child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean hasLabelContaining(Container root, String needle) {
        for (Component c : root.getComponents()) {
            if (c instanceof JLabel lbl && lbl.getText() != null && lbl.getText().contains(needle)) {
                return true;
            }
            if (c instanceof Container child && hasLabelContaining(child, needle)) {
                return true;
            }
        }
        return false;
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}

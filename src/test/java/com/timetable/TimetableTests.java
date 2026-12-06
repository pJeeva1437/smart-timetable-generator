package com.timetable;

import com.timetable.exceptions.OverloadedTeacherException;
import com.timetable.exceptions.SectionClashException;
import com.timetable.exceptions.TeacherClashException;
import com.timetable.model.CoreSubject;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Department;
import com.timetable.model.ElectiveSubject;
import com.timetable.model.LabSubject;
import com.timetable.model.SchoolLevel;
import com.timetable.model.Section;
import com.timetable.model.Subject;
import com.timetable.model.SubjectType;
import com.timetable.model.SubstitutionOverride;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;
import com.timetable.model.TimetableSlot;
import com.timetable.model.WeekParity;
import com.timetable.scheduler.ClashValidator;
import com.timetable.scheduler.ConstraintScheduler;
import com.timetable.scheduler.GenerationResult;
import com.timetable.scheduler.TimetableEditor;
import com.timetable.ui.MainFrame;
import com.timetable.util.ExportService;
import com.timetable.util.PersistenceManager;
import com.timetable.util.ReportGenerator;
import com.timetable.util.SampleDataFactory;
import com.timetable.util.WeekResolver;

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
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java unit test suite covering:
 * - Real-time daily schedule calculations (09:30 start, 60m periods, 20m break, 40m lunch)
 * - Polymorphism, key subjects vs normal subjects, lab 2+1 consecutive blocks
 * - Clash detection & custom exceptions (TeacherClashException, SectionClashException, OverloadedTeacherException)
 * - Pre-generation demand vs capacity diagnostics
 * - Full generation verification (no teacher clash, no section clash, exact period counts, nothing in break/lunch, consecutive labs)
 * - Week A/B, Holidays, 1-week substitutions, Persistence, CSV/TXT/PDF export
 * - Full 7-tab Swing UI walkthrough
 */
public class TimetableTests {
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=== Running Smart Timetable Generator Unit Tests ===");

        runTest("Daily Schedule Real Times (P1 09:30-10:30 .. P6 15:30-16:30)", TimetableTests::testDailyPeriodTimes);
        runTest("Polymorphism, Key Subjects > Normal, Lab 3 = 2+1 & Adjustable", TimetableTests::testPolymorphismAndAdjustable);
        runTest("Enum values() and valueOf()", TimetableTests::testEnums);
        runTest("TeacherClashException on Double Booking & Unavailable Slot", TimetableTests::testTeacherClashDetection);
        runTest("SectionClashException on Break/Lunch & Occupied Slot", TimetableTests::testSectionClashDetection);
        runTest("OverloadedTeacherException on Max Periods/Day", TimetableTests::testOverloadedTeacherDetection);
        runTest("Pre-Check Demand vs Capacity Diagnostics", TimetableTests::testDemandVsCapacityPreCheck);
        runTest("Manual Swap Validation & Stack Undo", TimetableTests::testSwapAndUndo);
        runTest("Scheduler Rules on Sample Data (10 teachers, 3 levels, 8 sections, 12 subjects)", TimetableTests::testSampleDataGenerationRules);
        runTest("Alternating Week A/B, Holiday, 1-Week Substitution & Teacher Standard View", TimetableTests::testWeekHandlingAndTeacherView);
        runTest("Persistence (CSV/JSON) & PDF/CSV/TXT Export With Times", TimetableTests::testPersistenceAndExport);
        runTest("Swing 7-Tab UI Walkthrough & Generate All Timetables", TimetableTests::testSwingGuiWalkthrough);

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

    private static void testDailyPeriodTimes() {
        TimetableConfig cfg = new TimetableConfig();
        assertEquals(8, cfg.getPeriodsPerDay(), "Default day has 8 grid slots (6 teaching + break + lunch)");
        assertEquals(6, cfg.getTeachingPeriodsPerDay(), "Default teaching periods = 6");
        assertEquals("P1 09:30-10:30", cfg.getPeriodHeader(0), "Period 1 time mismatch");
        assertEquals("P2 10:30-11:30", cfg.getPeriodHeader(1), "Period 2 time mismatch");
        assertEquals("BREAK 11:30-11:50", cfg.getPeriodHeader(2), "Break time mismatch");
        assertEquals("P3 11:50-12:50", cfg.getPeriodHeader(3), "Period 3 time mismatch");
        assertEquals("P4 12:50-13:50", cfg.getPeriodHeader(4), "Period 4 time mismatch");
        assertEquals("LUNCH 13:50-14:30", cfg.getPeriodHeader(5), "Lunch time mismatch");
        assertEquals("P5 14:30-15:30", cfg.getPeriodHeader(6), "Period 5 time mismatch");
        assertEquals("P6 15:30-16:30", cfg.getPeriodHeader(7), "Period 6 time mismatch");
        assertTrue(cfg.isBreakOrLunch(2) && cfg.isBreakOrLunch(5), "Break (2) and Lunch (5) must be marked non-teaching");
    }

    private static void testPolymorphismAndAdjustable() {
        Subject keyMath = Subject.create("MAT101", "Mathematics", SubjectType.CORE, Department.MATHEMATICS, 4, true, WeekParity.EVERY_WEEK);
        Subject normalSoc = Subject.create("SOC104", "Social Studies", SubjectType.CORE, Department.HUMANITIES, 4, false, WeekParity.EVERY_WEEK);
        Subject lab = Subject.create("CSL204", "Programming Lab", SubjectType.LAB, Department.COMPUTER_SCIENCE, 3, false, WeekParity.EVERY_WEEK);
        Subject elec = Subject.create("ELC302", "Cloud Computing", SubjectType.ELECTIVE, Department.ELECTRONICS, 3, false, WeekParity.EVERY_WEEK);

        assertTrue(keyMath instanceof CoreSubject, "MAT101 must be CoreSubject");
        assertTrue(lab instanceof LabSubject, "CSL204 must be LabSubject");
        assertTrue(elec instanceof ElectiveSubject, "ELC302 must be ElectiveSubject");

        assertEquals(6, keyMath.getPeriodsPerWeek(), "Key core subject should get 6 periods");
        assertEquals(4, normalSoc.getPeriodsPerWeek(), "Normal core subject should get 4 periods");
        assertTrue(keyMath.getPeriodsPerWeek() > normalSoc.getPeriodsPerWeek(), "Key subject must have more periods than normal");
        assertEquals(3, lab.getPeriodsPerWeek(), "Lab with base 3 keeps 3 periods (2 consecutive + 1)");
        assertEquals(2, lab.getBlockSize(), "Lab block size must be 2");
        assertEquals(1, keyMath.getBlockSize(), "Core block size must be 1");
        assertTrue(keyMath.getPriority() > lab.getPriority() && lab.getPriority() > normalSoc.getPriority()
                && normalSoc.getPriority() > elec.getPriority(), "Priority order invalid");

        keyMath.increasePeriods(1);
        assertEquals(7, keyMath.getPeriodsPerWeek(), "Adjustable.increasePeriods failed");
        keyMath.decreasePeriods(2);
        assertEquals(5, keyMath.getPeriodsPerWeek(), "Adjustable.decreasePeriods failed");
    }

    private static void testEnums() {
        assertEquals(6, Day.values().length, "Day enum should have 6 days Mon-Sat");
        assertEquals(Day.WEDNESDAY, Day.valueOf("WEDNESDAY"), "Day.valueOf failed");
        assertEquals(SchoolLevel.HIGH_SCHOOL, SchoolLevel.valueOf("HIGH_SCHOOL"), "SchoolLevel.valueOf failed");
        assertEquals(SubjectType.LAB, SubjectType.valueOf("LAB"), "SubjectType.valueOf failed");
        assertEquals(Department.COMPUTER_SCIENCE, Department.valueOf("COMPUTER_SCIENCE"), "Department.valueOf failed");
    }

    private static void testTeacherClashDetection() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        Section secA = store.findSectionById("HS-10-A");
        Section secB = store.findSectionById("HS-10-B");

        TimetableSlot slotA = new TimetableSlot(Day.MONDAY, 0, secA.getId(), TimetableSlot.SlotKind.REGULAR);
        slotA.setSubjectCode("MAT101");
        slotA.setTeacherId("T01");
        secA.getWeekAGrid()[0][0] = slotA;

        boolean doubleBookedThrew = false;
        try {
            ClashValidator.validateSlotAssignment(store, secB, WeekParity.WEEK_A, 0, 0, "T01", false);
        } catch (TeacherClashException ex) {
            doubleBookedThrew = true;
            assertEquals("T01", ex.getTeacherId(), "Teacher ID mismatch");
            assertEquals("HS-10-A", ex.getConflictingSectionId(), "Conflicting section mismatch");
        } catch (Exception ex) {
            throw new AssertionError("Unexpected exception: " + ex);
        }
        assertTrue(doubleBookedThrew, "Expected TeacherClashException for double-booked teacher");

        // T07 is unavailable on Mon P1 (0, 0)
        boolean unavailThrew = false;
        try {
            ClashValidator.validateSlotAssignment(store, store.findSectionById("UG-1-A"), WeekParity.WEEK_A, 0, 0, "T07", false);
        } catch (TeacherClashException ex) {
            unavailThrew = true;
        } catch (Exception ex) {
            throw new AssertionError("Unexpected exception: " + ex);
        }
        assertTrue(unavailThrew, "Expected TeacherClashException for unavailable slot");
    }

    private static void testSectionClashDetection() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        Section secA = store.findSectionById("HS-10-A");
        int breakIdx = store.getConfig().getBreakPeriodIndex();
        int lunchIdx = store.getConfig().getLunchPeriodIndex();

        for (int blocked : new int[]{breakIdx, lunchIdx}) {
            boolean threw = false;
            try {
                ClashValidator.validateSlotAssignment(store, secA, WeekParity.WEEK_A, 0, blocked, "T01", false);
            } catch (SectionClashException ex) {
                threw = true;
            } catch (Exception ex) {
                throw new AssertionError("Unexpected exception: " + ex);
            }
            assertTrue(threw, "Expected SectionClashException when scheduling into break/lunch index " + blocked);
        }

        TimetableSlot slot = new TimetableSlot(Day.MONDAY, 0, secA.getId(), TimetableSlot.SlotKind.REGULAR);
        slot.setSubjectCode("MAT101");
        slot.setTeacherId("T01");
        secA.getWeekAGrid()[0][0] = slot;

        boolean occupiedThrew = false;
        try {
            ClashValidator.validateSlotAssignment(store, secA, WeekParity.WEEK_A, 0, 0, "T03", false);
        } catch (SectionClashException ex) {
            occupiedThrew = true;
        } catch (Exception ex) {
            throw new AssertionError("Unexpected exception: " + ex);
        }
        assertTrue(occupiedThrew, "Expected SectionClashException for already occupied section slot");
    }

    private static void testOverloadedTeacherDetection() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        Teacher t01 = store.findTeacherById("T01"); // maxPeriodsPerDay = 5
        Section secA = store.findSectionById("HS-10-A");
        Section secB = store.findSectionById("HS-10-B");

        // Fill 5 teaching periods on Tuesday (day=1): indices 0, 1, 3, 4, 6 (skipping break=2, lunch=5)
        int[] validPeriods = {0, 1, 3, 4, 6};
        for (int p : validPeriods) {
            TimetableSlot s = new TimetableSlot(Day.TUESDAY, p, secA.getId(), TimetableSlot.SlotKind.REGULAR);
            s.setSubjectCode("MAT101");
            s.setTeacherId("T01");
            secA.getWeekAGrid()[1][p] = s;
        }

        boolean overloadThrew = false;
        try {
            ClashValidator.validateSlotAssignment(store, secB, WeekParity.WEEK_A, 1, 7, t01.getId(), false);
        } catch (OverloadedTeacherException ex) {
            overloadThrew = true;
            assertEquals(6, ex.getCurrentLoad(), "Load should be 6");
            assertEquals(5, ex.getMaxAllowed(), "Max should be 5");
        } catch (Exception ex) {
            throw new AssertionError("Unexpected exception: " + ex);
        }
        assertTrue(overloadThrew, "Expected OverloadedTeacherException when exceeding maxPeriodsPerDay");
    }

    private static void testDemandVsCapacityPreCheck() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        // Force T01 to have impossible load (> 29 available slots: 6 days * 5 max = 30 minus 1 unavailable = 29)
        store.findSectionById("HS-8-A").assignSubject("MAT101", "T01");
        store.findSectionById("HS-9-A").assignSubject("MAT101", "T01");
        store.findSectionById("PG-1-A").assignSubject("MAT101", "T01"); // T01 now has 6*6 = 36 periods!

        ConstraintScheduler scheduler = new ConstraintScheduler();
        List<String> issues = scheduler.checkDemandVsCapacity(store);
        assertTrue(!issues.isEmpty(), "Pre-check must catch teacher demand exceeding capacity");
        boolean foundT01 = issues.stream().anyMatch(m -> m.contains("T01") && m.contains("needs 36"));
        assertTrue(foundT01, "Pre-check message must report T01 needs 36 periods vs available slots: " + issues);
    }

    private static void testSwapAndUndo() throws Exception {
        DataStore store = SampleDataFactory.createSampleDataStore();
        Section secA = store.findSectionById("HS-10-A");
        Section secB = store.findSectionById("HS-10-B");

        TimetableSlot s1 = new TimetableSlot(Day.MONDAY, 0, secA.getId(), TimetableSlot.SlotKind.REGULAR);
        s1.setSubjectCode("MAT101");
        s1.setTeacherId("T01");
        secA.getWeekAGrid()[0][0] = s1;

        TimetableSlot s2 = new TimetableSlot(Day.MONDAY, 1, secA.getId(), TimetableSlot.SlotKind.REGULAR);
        s2.setSubjectCode("ENG103");
        s2.setTeacherId("T05");
        secA.getWeekAGrid()[0][1] = s2;

        TimetableSlot conflict = new TimetableSlot(Day.MONDAY, 1, secB.getId(), TimetableSlot.SlotKind.REGULAR);
        conflict.setSubjectCode("MAT101");
        conflict.setTeacherId("T01");
        secB.getWeekAGrid()[0][1] = conflict;

        TimetableEditor editor = new TimetableEditor();
        boolean clashCaught = false;
        try {
            editor.swapSlots(store, secA, WeekParity.WEEK_A, 0, 0, 0, 1);
        } catch (TeacherClashException ex) {
            clashCaught = true;
        }
        assertTrue(clashCaught, "Swap creating a teacher clash must throw TeacherClashException");
        assertEquals(0, editor.getUndoCount(), "Failed swap must not push to Undo stack");

        editor.swapSlots(store, secA, WeekParity.WEEK_A, 0, 0, 0, 3);
        assertEquals(1, editor.getUndoCount(), "Valid swap must push onto Stack");
        assertEquals("MAT101", secA.getWeekAGrid()[0][3].getSubjectCode(), "MAT101 should move to P3");
        assertEquals(TimetableSlot.SlotKind.FREE, secA.getWeekAGrid()[0][0].getSlotKind(), "P1 should now be FREE");

        editor.undoLastEdit(store);
        assertEquals(0, editor.getUndoCount(), "Undo must pop from Stack");
        assertEquals("MAT101", secA.getWeekAGrid()[0][0].getSubjectCode(), "Undo must restore MAT101 to P1");
    }

    private static void testSampleDataGenerationRules() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        assertEquals(10, store.getTeachersArray().length, "Must have 10 sample teachers");
        assertEquals(12, store.getSubjectsArray().length, "Must have 12 sample subjects");
        assertEquals(8, store.getSectionsArray().length, "Must have 8 sample sections");

        ConstraintScheduler scheduler = new ConstraintScheduler();
        GenerationResult result = scheduler.generate(store, null);

        assertTrue(result.isSuccess(), "Sample timetable generation must succeed cleanly: " + result.getUnmetConstraints());
        assertEquals(result.getTotalUnits(), result.getPlacedUnits(), "All blocks must be placed");

        TimetableConfig cfg = store.getConfig();
        int breakIdx = cfg.getBreakPeriodIndex();
        int lunchIdx = cfg.getLunchPeriodIndex();

        // 1. No teacher clash, nothing in break/lunch, no unavailable slot, labs consecutive, max 2/day/subject
        for (int d = 0; d < cfg.getWorkingDays(); d++) {
            for (int p = 0; p < cfg.getPeriodsPerDay(); p++) {
                Set<String> seenTeachers = new HashSet<>();
                for (Section sec : store.getSectionsArray()) {
                    TimetableSlot slot = sec.getWeekAGrid()[d][p];
                    if (p == breakIdx) {
                        assertEquals(TimetableSlot.SlotKind.BREAK, slot.getSlotKind(), "Break slot must remain BREAK");
                        assertTrue(!slot.isOccupiedTeachingSlot(), "Nothing may be scheduled in BREAK");
                    } else if (p == lunchIdx) {
                        assertEquals(TimetableSlot.SlotKind.LUNCH, slot.getSlotKind(), "Lunch slot must remain LUNCH");
                        assertTrue(!slot.isOccupiedTeachingSlot(), "Nothing may be scheduled in LUNCH");
                    }

                    if (slot.isOccupiedTeachingSlot()) {
                        String tid = slot.getTeacherId();
                        assertTrue(!seenTeachers.contains(tid), "Teacher clash for " + tid + " at D" + d + "P" + p);
                        seenTeachers.add(tid);

                        Teacher teacher = store.findTeacherById(tid);
                        assertTrue(!teacher.isUnavailable(d, p), "Teacher " + tid + " scheduled in unavailable slot D" + d + "P" + p);

                        if (slot.getLabPart() == 1) {
                            assertTrue(p + 1 < cfg.getPeriodsPerDay(), "Lab part 1 cannot be last period");
                            assertTrue(!cfg.isBreakOrLunch(p + 1), "Lab cannot span across break/lunch");
                            TimetableSlot next = sec.getWeekAGrid()[d][p + 1];
                            assertEquals(2, next.getLabPart(), "Lab part 2 must immediately follow Lab part 1");
                            assertEquals(slot.getSubjectCode(), next.getSubjectCode(), "Consecutive lab parts must match subject");
                        }
                    }
                }
            }

            for (Teacher t : store.getTeachersArray()) {
                int load = ClashValidator.countTeacherPeriodsOnDay(store, WeekParity.WEEK_A, t.getId(), d);
                assertTrue(load <= t.getMaxPeriodsPerDay(), "Teacher " + t.getId() + " exceeded daily max on day " + d);
            }
        }

        // 2. Exact period counts per subject per section & max 2/day per subject per section
        for (Section sec : store.getSectionsArray()) {
            Map<String, Integer> placedCounts = new HashMap<>();
            for (int d = 0; d < cfg.getWorkingDays(); d++) {
                Map<String, Integer> dayCounts = new HashMap<>();
                for (int p = 0; p < cfg.getPeriodsPerDay(); p++) {
                    TimetableSlot slot = sec.getWeekAGrid()[d][p];
                    if (slot.isOccupiedTeachingSlot()) {
                        String code = slot.getSubjectCode();
                        placedCounts.put(code, placedCounts.getOrDefault(code, 0) + 1);
                        int dc = dayCounts.getOrDefault(code, 0) + 1;
                        dayCounts.put(code, dc);
                        assertTrue(dc <= 2, "Subject " + code + " appeared >2 times on day " + d + " in " + sec.getId());
                    }
                }
            }
            for (String code : sec.getSubjectCodeArray()) {
                Subject sub = store.findSubjectByCode(code);
                int expected = sec.getRequiredPeriods(sub);
                int actual = placedCounts.getOrDefault(code, 0);
                assertEquals(expected, actual, "Period count mismatch for " + sec.getId() + " " + code);
            }
        }

        ReportGenerator.UtilizationReport report = ReportGenerator.generateReport(store);
        assertTrue(report.unassignedItems.isEmpty(), "All sample assignments must be placed");
        assertTrue(report.workloadRows.stream().noneMatch(r -> r.standardBreakdown.equals("-")),
                "Every sample teacher must have standard breakdown");
    }

    private static void testWeekHandlingAndTeacherView() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        store.getConfig().setAlternatingWeeksEnabled(true);
        store.findSubjectByCode("ELC302").setWeekParity(WeekParity.WEEK_A);
        store.findSubjectByCode("ELC303").setWeekParity(WeekParity.WEEK_B);

        GenerationResult result = new ConstraintScheduler().generate(store, null);
        assertTrue(result.isSuccess(), "Alternating Week A/B generation should succeed: " + result.getUnmetConstraints());

        Section hs10B = store.findSectionById("HS-10-B");
        LocalDate weekAStart = LocalDate.of(2026, 1, 5);
        LocalDate weekBStart = LocalDate.of(2026, 1, 12);

        assertEquals(WeekParity.WEEK_A, WeekResolver.resolveParityForWeek(store.getConfig(), weekAStart), "Week 1 must be Week A");
        assertEquals(WeekParity.WEEK_B, WeekResolver.resolveParityForWeek(store.getConfig(), weekBStart), "Week 2 must be Week B");

        TimetableSlot[][] holidayWeek = WeekResolver.resolveSectionWeekGrid(store, hs10B, LocalDate.of(2026, 1, 26));
        assertEquals(TimetableSlot.SlotKind.HOLIDAY, holidayWeek[0][0].getSlotKind(), "Jan 26 Monday must resolve as HOLIDAY");
        assertTrue(hs10B.getWeekAGrid()[0][0].getSlotKind() != TimetableSlot.SlotKind.HOLIDAY, "Base grid must not mutate on holiday");

        // Verify Teacher-wise grid shows Standard Label + Subject + Time
        Teacher t01 = store.findTeacherById("T01");
        String[][] tGrid = WeekResolver.buildTeacherScheduleGrid(store, t01, WeekParity.WEEK_A, null);
        boolean foundStandardAndTime = false;
        for (int d = 0; d < tGrid.length; d++) {
            for (int p = 0; p < tGrid[d].length; p++) {
                if (tGrid[d][p].contains("10th Std") && tGrid[d][p].contains("Mathematics")
                        && tGrid[d][p].contains(store.getConfig().getSlotTimeRange(p))) {
                    foundStandardAndTime = true;
                    break;
                }
            }
        }
        assertTrue(foundStandardAndTime, "Teacher-wise view must show Standard, Subject, and Period Time");

        List<WeekResolver.TeacherStandardSummaryRow> summary = WeekResolver.buildTeacherSummary(store, t01);
        assertEquals(3, summary.size(), "T01 handles 3 standards (10th Std A, 10th Std B, UG 1st Year CSE A)");

        // 1-week substitution override
        int targetP = -1;
        for (int p = 0; p < store.getConfig().getPeriodsPerDay(); p++) {
            if (hs10B.getWeekAGrid()[1][p].isOccupiedTeachingSlot()) {
                targetP = p;
                break;
            }
        }
        assertTrue(targetP >= 0, "Should find an occupied slot on Tuesday");
        String origTeacher = hs10B.getWeekAGrid()[1][targetP].getTeacherId();
        String subTeacher = origTeacher.equals("T07") ? "T09" : "T07";
        store.getSubstitutionOverrides().add(new SubstitutionOverride(
                weekAStart, Day.TUESDAY, targetP, hs10B.getId(), origTeacher, subTeacher, "Medical Leave"));

        TimetableSlot[][] resolvedWeekA = WeekResolver.resolveSectionWeekGrid(store, hs10B, weekAStart);
        assertTrue(resolvedWeekA[1][targetP].isSubstituted(), "Override slot must be marked substituted");
        assertEquals(subTeacher, resolvedWeekA[1][targetP].getTeacherId(), "Substitute teacher must appear");
        assertEquals(origTeacher, hs10B.getWeekAGrid()[1][targetP].getTeacherId(), "Base teacher must remain unchanged");
    }

    private static void testPersistenceAndExport() throws Exception {
        DataStore store = SampleDataFactory.createSampleDataStore();
        new ConstraintScheduler().generate(store, null);

        File tempDir = Files.createTempDirectory("timetable_test_").toFile();
        PersistenceManager pm = new PersistenceManager(tempDir.getAbsolutePath());
        pm.saveAll(store);

        DataStore reloaded = new DataStore();
        pm.loadAll(reloaded);
        assertEquals(10, reloaded.getTeachersArray().length, "Reloaded teacher count mismatch");
        assertEquals(12, reloaded.getSubjectsArray().length, "Reloaded subject count mismatch");
        assertEquals(8, reloaded.getSectionsArray().length, "Reloaded section count mismatch");
        assertEquals("P1 09:30-10:30", reloaded.getConfig().getPeriodHeader(0), "Reloaded config time header mismatch");
        assertEquals("10th Std B", reloaded.findSectionById("HS-10-B").getStandardLabel(), "Reloaded standard label mismatch");

        File csvFile = new File(tempDir, "sec.csv");
        File txtFile = new File(tempDir, "all.txt");
        File pdfFile = new File(tempDir, "all.pdf");
        ExportService.exportSectionToCsv(reloaded, reloaded.findSectionById("HS-10-A"), WeekParity.WEEK_A, null, csvFile);
        ExportService.exportAllSectionsToText(reloaded, WeekParity.WEEK_A, null, txtFile);
        ExportService.exportAllSectionsToPdf(reloaded, WeekParity.WEEK_A, null, pdfFile);

        String csvText = Files.readString(csvFile.toPath(), StandardCharsets.UTF_8);
        String txtText = Files.readString(txtFile.toPath(), StandardCharsets.UTF_8);
        assertTrue(csvText.contains("P1 09:30-10:30") && csvText.contains("BREAK 11:30-11:50")
                && csvText.contains("LUNCH 13:50-14:30"), "CSV export must include real time headers");
        assertTrue(txtText.contains("P1 09:30-10:30") && txtText.contains("09:30-10:30"), "TXT export must include times");
        String pdfHeader = new String(Files.readAllBytes(pdfFile.toPath()), 0, 8, StandardCharsets.US_ASCII);
        assertTrue(pdfHeader.startsWith("%PDF-1.4"), "PDF file must start with %PDF-1.4");
    }

    private static void testSwingGuiWalkthrough() throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }
        DataStore store = SampleDataFactory.createSampleDataStore();
        File tempDir = Files.createTempDirectory("timetable_gui_test_").toFile();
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
            assertTrue(mainTabs != null && mainTabs.getTabCount() == 7, "MainFrame must have 7 tabs");
            assertEquals("Generate Timetable", mainTabs.getTitleAt(3), "Tab 3 must be Generate Timetable");
            assertEquals("Section-wise", mainTabs.getTitleAt(4), "Tab 4 must be Section-wise");
            assertEquals("Teacher-wise", mainTabs.getTitleAt(5), "Tab 5 must be Teacher-wise");
            assertEquals("Reports", mainTabs.getTitleAt(6), "Tab 6 must be Reports");

            JButton generateBtn = findButton(frame, "Generate All Timetables");
            assertTrue(generateBtn != null, "Generate All Timetables button must exist");
            SwingUtilities.invokeAndWait(generateBtn::doClick);

            long deadline = System.currentTimeMillis() + 10_000;
            while (System.currentTimeMillis() < deadline) {
                final boolean[] done = new boolean[1];
                SwingUtilities.invokeAndWait(() -> done[0] = generateBtn.isEnabled() && hasGeneratedStatus(frame));
                if (done[0]) {
                    break;
                }
                Thread.sleep(50);
            }
            final boolean[] ok = new boolean[1];
            SwingUtilities.invokeAndWait(() -> ok[0] = generateBtn.isEnabled() && hasGeneratedStatus(frame));
            assertTrue(ok[0], "Generation button must complete and report success");

            // Click through every tab: Teachers(0), Subjects(1), Classes & Sections(2), Section-wise(4), Teacher-wise(5), Reports(6)
            for (int idx : new int[]{0, 1, 2, 4}) {
                final int tabIdx = idx;
                SwingUtilities.invokeAndWait(() -> mainTabs.setSelectedIndex(tabIdx));
            }

            // Section-wise view: switch sections, verify time header, perform Swap + Undo
            @SuppressWarnings("unchecked")
            JComboBox<String> sectionCombo = findComboWithPrefix(mainTabs.getComponentAt(4), "8th Std A");
            assertTrue(sectionCombo != null && sectionCombo.getItemCount() == 8, "Section combo must have 8 sections");
            JTable sectionTable = findFirstTable((Container) mainTabs.getComponentAt(4));
            assertTrue(sectionTable != null && sectionTable.getColumnCount() == 9, "Section grid must have Day + 8 slot columns");
            assertEquals("P1 09:30-10:30", sectionTable.getColumnName(1), "Column 1 header must include P1 09:30-10:30");
            assertEquals("BREAK 11:30-11:50", sectionTable.getColumnName(3), "Column 3 header must include BREAK 11:30-11:50");
            assertEquals("LUNCH 13:50-14:30", sectionTable.getColumnName(6), "Column 6 header must include LUNCH 13:50-14:30");

            Section hs8A = store.findSectionById("HS-8-A");
            int[] swapPair = findValidUiSwapPair(store, hs8A);
            assertTrue(swapPair != null, "Should find a valid non-lab swap pair in HS-8-A");
            int r1 = swapPair[0], c1 = swapPair[1] + 1;
            int r2 = swapPair[2], c2 = swapPair[3] + 1;
            String origCode1 = hs8A.getWeekAGrid()[r1][c1 - 1].getSubjectCode();
            String origCode2 = hs8A.getWeekAGrid()[r2][c2 - 1].getSubjectCode();

            JButton swapBtn = findButton((Container) mainTabs.getComponentAt(4), "Select & Swap Two Slots");
            assertTrue(swapBtn != null, "Swap button must exist");
            SwingUtilities.invokeAndWait(() -> {
                swapBtn.doClick();
                Rectangle rect1 = sectionTable.getCellRect(r1, c1, false);
                sectionTable.dispatchEvent(new MouseEvent(sectionTable, MouseEvent.MOUSE_CLICKED,
                        System.currentTimeMillis(), 0, rect1.x + 5, rect1.y + 5, 1, false));
                Rectangle rect2 = sectionTable.getCellRect(r2, c2, false);
                sectionTable.dispatchEvent(new MouseEvent(sectionTable, MouseEvent.MOUSE_CLICKED,
                        System.currentTimeMillis(), 0, rect2.x + 5, rect2.y + 5, 1, false));
            });

            assertEquals(origCode2, hs8A.getWeekAGrid()[r1][c1 - 1].getSubjectCode(), "UI swap must move slot 2 into slot 1");
            assertEquals(origCode1, hs8A.getWeekAGrid()[r2][c2 - 1].getSubjectCode(), "UI swap must move slot 1 into slot 2");

            JButton undoBtn = findButton((Container) mainTabs.getComponentAt(4), "Undo (1)");
            assertTrue(undoBtn != null && undoBtn.isEnabled(), "Undo (1) must be enabled");
            SwingUtilities.invokeAndWait(undoBtn::doClick);
            assertEquals(origCode1, hs8A.getWeekAGrid()[r1][c1 - 1].getSubjectCode(), "Undo must restore slot 1");
            assertEquals(origCode2, hs8A.getWeekAGrid()[r2][c2 - 1].getSubjectCode(), "Undo must restore slot 2");

            // Teacher-wise tab (5)
            SwingUtilities.invokeAndWait(() -> mainTabs.setSelectedIndex(5));
            @SuppressWarnings("unchecked")
            JComboBox<String> teacherCombo = findComboWithPrefix(mainTabs.getComponentAt(5), "T01");
            assertTrue(teacherCombo != null && teacherCombo.getItemCount() == 10, "Teacher combo must have 10 teachers");
            SwingUtilities.invokeAndWait(() -> teacherCombo.setSelectedIndex(1));

            // Reports tab (6)
            SwingUtilities.invokeAndWait(() -> mainTabs.setSelectedIndex(6));
            assertTrue(hasLabelContaining((Container) mainTabs.getComponentAt(6), "hrs"), "Reports tab must show avg teacher hours");
        } finally {
            SwingUtilities.invokeAndWait(frame::dispose);
        }
    }

    private static int[] findValidUiSwapPair(DataStore store, Section sec) {
        TimetableSlot[][] grid = sec.getWeekAGrid();
        for (int d1 = 0; d1 < grid.length; d1++) {
            for (int p1 = 0; p1 < grid[d1].length; p1++) {
                TimetableSlot s1 = grid[d1][p1];
                if (!s1.isOccupiedTeachingSlot() || s1.getLabPart() > 0) {
                    continue;
                }
                for (int d2 = 0; d2 < grid.length; d2++) {
                    for (int p2 = 0; p2 < grid[d2].length; p2++) {
                        if (d1 == d2 && p1 == p2) {
                            continue;
                        }
                        TimetableSlot s2 = grid[d2][p2];
                        if (s2.isBreakOrLunch() || s2.getLabPart() > 0) {
                            continue;
                        }
                        if (s1.getSubjectCode().equals(s2.getSubjectCode())) {
                            continue;
                        }
                        try {
                            ClashValidator.validateSwap(store, sec, WeekParity.WEEK_A, d1, p1, d2, p2);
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

    private static boolean hasGeneratedStatus(Container root) {
        for (Component c : root.getComponents()) {
            if (c instanceof JLabel lbl && lbl.getText() != null
                    && lbl.getText().contains("Generated conflict-free timetable")) {
                return true;
            }
            if (c instanceof Container child && hasGeneratedStatus(child)) {
                return true;
            }
        }
        return false;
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

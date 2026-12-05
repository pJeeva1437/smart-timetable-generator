package com.timetable;

import com.timetable.exceptions.OverloadedTeacherException;
import com.timetable.exceptions.SectionClashException;
import com.timetable.exceptions.TeacherClashException;
import com.timetable.model.CoreSubject;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Department;
import com.timetable.model.ElectiveSubject;
import com.timetable.model.Holiday;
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
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.List;

/**
 * Pure-Java unit test suite covering clash detection, custom exceptions,
 * polymorphism, scheduler constraints, Stack undo, Week A/B + holidays/substitutions,
 * persistence, and PDF/CSV/TXT export.
 */
public class TimetableTests {
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=== Running Smart Timetable Generator Unit Tests ===");

        runTest("Polymorphism & Adjustable Subject Hierarchy", TimetableTests::testPolymorphismAndAdjustable);
        runTest("Enum values() and valueOf()", TimetableTests::testEnums);
        runTest("TeacherClashException on Double Booking", TimetableTests::testTeacherClashDetection);
        runTest("TeacherClashException on Unavailable Slot", TimetableTests::testTeacherUnavailableDetection);
        runTest("SectionClashException on Break Slot & Occupied Slot", TimetableTests::testSectionClashDetection);
        runTest("OverloadedTeacherException on Max Periods/Day", TimetableTests::testOverloadedTeacherDetection);
        runTest("Manual Swap Validation & Stack Undo", TimetableTests::testSwapAndUndo);
        runTest("Constraint Scheduler on Sample Data (8 teachers, 3 levels, 6 sections, 10 subjects)", TimetableTests::testSampleDataGeneration);
        runTest("Alternating Week A / Week B & Holiday / 1-Week Substitution", TimetableTests::testWeekHandlingAndOverrides);
        runTest("Persistence (CSV/JSON) & PDF/CSV/TXT Export", TimetableTests::testPersistenceAndExport);
        runTest("Swing MainFrame Construction & Full Tab Walkthrough", TimetableTests::testSwingGuiAndGenerateButton);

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

    private static void testPolymorphismAndAdjustable() {
        Subject keyMath = Subject.create("MAT101", "Mathematics", SubjectType.CORE, Department.MATHEMATICS, 4, true, WeekParity.EVERY_WEEK);
        Subject normalEng = Subject.create("ENG102", "English", SubjectType.CORE, Department.ENGLISH, 4, false, WeekParity.EVERY_WEEK);
        Subject lab = Subject.create("CSL203", "Prog Lab", SubjectType.LAB, Department.COMPUTER_SCIENCE, 2, false, WeekParity.EVERY_WEEK);
        Subject elec = Subject.create("ELC301", "Analytics", SubjectType.ELECTIVE, Department.COMMERCE, 3, false, WeekParity.EVERY_WEEK);

        assertTrue(keyMath instanceof CoreSubject, "MAT101 must be CoreSubject");
        assertTrue(lab instanceof LabSubject, "CSL203 must be LabSubject");
        assertTrue(elec instanceof ElectiveSubject, "ELC301 must be ElectiveSubject");

        assertEquals(6, keyMath.getPeriodsPerWeek(), "Key core subject should get +2 periods");
        assertEquals(4, normalEng.getPeriodsPerWeek(), "Normal core subject keeps 4 periods");
        assertEquals(2, lab.getBlockSize(), "Lab block size must be 2");
        assertEquals(1, keyMath.getBlockSize(), "Core block size must be 1");
        assertTrue(keyMath.getPriority() > lab.getPriority() && lab.getPriority() > normalEng.getPriority()
                && normalEng.getPriority() > elec.getPriority(), "Priority order invalid");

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

        // Place T01 in secA at Mon P1 (day=0, period=0)
        TimetableSlot slotA = new TimetableSlot(Day.MONDAY, 0, secA.getId(), TimetableSlot.SlotKind.REGULAR);
        slotA.setSubjectCode("MAT101");
        slotA.setTeacherId("T01");
        secA.getWeekAGrid()[0][0] = slotA;

        boolean threw = false;
        try {
            ClashValidator.validateSlotAssignment(store, secB, WeekParity.WEEK_A, 0, 0, "T01", false);
        } catch (TeacherClashException ex) {
            threw = true;
            assertEquals("T01", ex.getTeacherId(), "Teacher ID mismatch");
            assertEquals("HS-10-A", ex.getConflictingSectionId(), "Conflicting section mismatch");
        } catch (Exception ex) {
            throw new AssertionError("Unexpected exception: " + ex);
        }
        assertTrue(threw, "Expected TeacherClashException for double-booked teacher");
    }

    private static void testTeacherUnavailableDetection() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        Section secA = store.findSectionById("UG-1-A");
        // T02 is unavailable on Mon P1 (0, 0)
        boolean threw = false;
        try {
            ClashValidator.validateSlotAssignment(store, secA, WeekParity.WEEK_A, 0, 0, "T02", false);
        } catch (TeacherClashException ex) {
            threw = true;
        } catch (Exception ex) {
            throw new AssertionError("Unexpected exception: " + ex);
        }
        assertTrue(threw, "Expected TeacherClashException for unavailable slot");
    }

    private static void testSectionClashDetection() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        Section secA = store.findSectionById("HS-10-A");
        int breakIdx = store.getConfig().getBreakPeriodIndex();

        boolean breakThrew = false;
        try {
            ClashValidator.validateSlotAssignment(store, secA, WeekParity.WEEK_A, 0, breakIdx, "T01", false);
        } catch (SectionClashException ex) {
            breakThrew = true;
        } catch (Exception ex) {
            throw new AssertionError("Unexpected exception: " + ex);
        }
        assertTrue(breakThrew, "Expected SectionClashException when scheduling into BREAK");

        // Place a regular slot and try placing another without overwrite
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
        Section secB = store.findSectionById("UG-1-A");

        // Fill 5 periods on Tuesday (day=1) for T01 across valid non-break slots (0,1,3,4,6)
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

    private static void testSwapAndUndo() throws Exception {
        DataStore store = SampleDataFactory.createSampleDataStore();
        Section secA = store.findSectionById("HS-10-A");
        Section ugA = store.findSectionById("UG-1-A");

        TimetableSlot s1 = new TimetableSlot(Day.MONDAY, 0, secA.getId(), TimetableSlot.SlotKind.REGULAR);
        s1.setSubjectCode("MAT101");
        s1.setTeacherId("T01");
        secA.getWeekAGrid()[0][0] = s1;

        TimetableSlot s2 = new TimetableSlot(Day.MONDAY, 1, secA.getId(), TimetableSlot.SlotKind.REGULAR);
        s2.setSubjectCode("ENG102");
        s2.setTeacherId("T03");
        secA.getWeekAGrid()[0][1] = s2;

        // Also put T01 in UG-1-A at Mon P2 (index 1) so swapping (0,0)<->(0,1) in HS-10-A causes TeacherClashException
        TimetableSlot conflict = new TimetableSlot(Day.MONDAY, 1, ugA.getId(), TimetableSlot.SlotKind.REGULAR);
        conflict.setSubjectCode("MAT101");
        conflict.setTeacherId("T01");
        ugA.getWeekAGrid()[0][1] = conflict;

        TimetableEditor editor = new TimetableEditor();
        boolean clashCaught = false;
        try {
            editor.swapSlots(store, secA, WeekParity.WEEK_A, 0, 0, 0, 1);
        } catch (TeacherClashException ex) {
            clashCaught = true;
        }
        assertTrue(clashCaught, "Swap creating a teacher clash must throw TeacherClashException");
        assertEquals(0, editor.getUndoCount(), "Failed swap must not push to Undo stack");

        // Now swap (0,0) with free slot (0,3) where T01 is free
        editor.swapSlots(store, secA, WeekParity.WEEK_A, 0, 0, 0, 3);
        assertEquals(1, editor.getUndoCount(), "Valid swap must push onto Stack");
        assertEquals("MAT101", secA.getWeekAGrid()[0][3].getSubjectCode(), "MAT101 should move to P4");
        assertEquals(TimetableSlot.SlotKind.FREE, secA.getWeekAGrid()[0][0].getSlotKind(), "P1 should now be FREE");

        editor.undoLastEdit(store);
        assertEquals(0, editor.getUndoCount(), "Undo must pop from Stack");
        assertEquals("MAT101", secA.getWeekAGrid()[0][0].getSubjectCode(), "Undo must restore MAT101 to P1");
    }

    private static void testSampleDataGeneration() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        assertEquals(8, store.getTeachersArray().length, "Must have 8 sample teachers");
        assertEquals(10, store.getSubjectsArray().length, "Must have 10 sample subjects");
        assertEquals(6, store.getSectionsArray().length, "Must have 6 sample sections");

        ConstraintScheduler scheduler = new ConstraintScheduler();
        GenerationResult result = scheduler.generate(store, null);

        assertTrue(result.isSuccess(), "Sample timetable generation must succeed without unmet constraints: " + result.getUnmetConstraints());
        assertEquals(result.getTotalUnits(), result.getPlacedUnits(), "All blocks must be placed");

        TimetableConfig cfg = store.getConfig();
        // Verify ZERO teacher clashes, ZERO unavailability violations, ZERO daily overload, and consecutive labs
        for (int d = 0; d < cfg.getWorkingDays(); d++) {
            for (int p = 0; p < cfg.getPeriodsPerDay(); p++) {
                java.util.Set<String> seenTeachers = new java.util.HashSet<>();
                for (Section sec : store.getSectionsArray()) {
                    TimetableSlot slot = sec.getWeekAGrid()[d][p];
                    if (slot.isOccupiedTeachingSlot()) {
                        String tid = slot.getTeacherId();
                        assertTrue(!seenTeachers.contains(tid), "Teacher clash detected for " + tid + " at D" + d + "P" + p);
                        seenTeachers.add(tid);
                        Teacher teacher = store.findTeacherById(tid);
                        assertTrue(!teacher.isUnavailable(d, p), "Teacher " + tid + " scheduled in unavailable slot D" + d + "P" + p);
                        if (slot.getLabPart() == 1) {
                            assertTrue(p + 1 < cfg.getPeriodsPerDay(), "Lab part 1 at end of day");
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

        ReportGenerator.UtilizationReport report = ReportGenerator.generateReport(store);
        assertTrue(report.totalWeeklyHours > 0, "Report total weekly hours must be positive");
        assertTrue(report.unassignedItems.isEmpty(), "All sample assignments must be placed");
    }

    private static void testWeekHandlingAndOverrides() {
        DataStore store = SampleDataFactory.createSampleDataStore();
        store.getConfig().setAlternatingWeeksEnabled(true);
        ConstraintScheduler scheduler = new ConstraintScheduler();
        GenerationResult result = scheduler.generate(store, null);
        assertTrue(result.isSuccess(), "Alternating Week A/B generation should succeed");

        Section hsA = store.findSectionById("HS-10-A");
        LocalDate weekAStart = LocalDate.of(2026, 1, 5); // Semester start -> Week A
        LocalDate weekBStart = LocalDate.of(2026, 1, 12); // +1 week -> Week B

        assertEquals(WeekParity.WEEK_A, WeekResolver.resolveParityForWeek(store.getConfig(), weekAStart), "Week 1 must be Week A");
        assertEquals(WeekParity.WEEK_B, WeekResolver.resolveParityForWeek(store.getConfig(), weekBStart), "Week 2 must be Week B");

        // Holiday on 2026-01-26 (Monday of Week 4)
        TimetableSlot[][] holidayWeek = WeekResolver.resolveSectionWeekGrid(store, hsA, LocalDate.of(2026, 1, 26));
        assertEquals(TimetableSlot.SlotKind.HOLIDAY, holidayWeek[0][0].getSlotKind(), "Jan 26 Monday must resolve as HOLIDAY");
        // Base timetable remains intact
        assertTrue(hsA.getWeekAGrid()[0][0].getSlotKind() != TimetableSlot.SlotKind.HOLIDAY, "Base grid must not be modified by holiday");

        // Find an occupied slot in HS-10-A on Tuesday (d=1) and add 1-week substitution override for weekAStart
        int targetP = -1;
        for (int p = 0; p < store.getConfig().getPeriodsPerDay(); p++) {
            if (hsA.getWeekAGrid()[1][p].isOccupiedTeachingSlot()) {
                targetP = p;
                break;
            }
        }
        assertTrue(targetP >= 0, "Should find an occupied slot on Tuesday");
        String origTeacher = hsA.getWeekAGrid()[1][targetP].getTeacherId();
        String subTeacher = origTeacher.equals("T06") ? "T08" : "T06";
        store.getSubstitutionOverrides().add(new SubstitutionOverride(
                weekAStart, Day.TUESDAY, targetP, hsA.getId(), origTeacher, subTeacher, "Medical Leave"));

        TimetableSlot[][] resolvedWeekA = WeekResolver.resolveSectionWeekGrid(store, hsA, weekAStart);
        assertTrue(resolvedWeekA[1][targetP].isSubstituted(), "Override slot must be marked substituted");
        assertEquals(subTeacher, resolvedWeekA[1][targetP].getTeacherId(), "Substitute teacher must appear for chosen week");
        assertEquals(origTeacher, hsA.getWeekAGrid()[1][targetP].getTeacherId(), "Base timetable teacher must remain unchanged");
    }

    private static void testPersistenceAndExport() throws Exception {
        DataStore store = SampleDataFactory.createSampleDataStore();
        new ConstraintScheduler().generate(store, null);

        File tempDir = Files.createTempDirectory("timetable_test_").toFile();
        PersistenceManager pm = new PersistenceManager(tempDir.getAbsolutePath());
        pm.saveAll(store);

        DataStore reloaded = new DataStore();
        pm.loadAll(reloaded);
        assertEquals(8, reloaded.getTeachersArray().length, "Reloaded teacher count mismatch");
        assertEquals(10, reloaded.getSubjectsArray().length, "Reloaded subject count mismatch");
        assertEquals(6, reloaded.getSectionsArray().length, "Reloaded section count mismatch");

        File csvFile = new File(tempDir, "sec.csv");
        File txtFile = new File(tempDir, "all.txt");
        File pdfFile = new File(tempDir, "all.pdf");
        ExportService.exportSectionToCsv(reloaded, reloaded.findSectionById("HS-10-A"), WeekParity.WEEK_A, null, csvFile);
        ExportService.exportAllSectionsToText(reloaded, WeekParity.WEEK_A, null, txtFile);
        ExportService.exportAllSectionsToPdf(reloaded, WeekParity.WEEK_A, null, pdfFile);

        assertTrue(csvFile.length() > 50, "CSV file should not be empty");
        assertTrue(txtFile.length() > 200, "TXT file should not be empty");
        String pdfHeader = new String(Files.readAllBytes(pdfFile.toPath()), 0, 8, java.nio.charset.StandardCharsets.US_ASCII);
        assertTrue(pdfHeader.startsWith("%PDF-1.4"), "PDF file must start with %PDF-1.4");
    }

    private static void testSwingGuiAndGenerateButton() throws Exception {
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
            JButton generateBtn = findButton(frame, "Generate All Timetables");
            assertTrue(generateBtn != null, "Generate All Timetables button must exist in MainFrame");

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
            assertTrue(ok[0], "Clicking Generate All Timetables must finish and update status text");

            Section hsA = store.findSectionById("HS-10-A");
            int occupied = 0;
            for (TimetableSlot[] row : hsA.getWeekAGrid()) {
                for (TimetableSlot slot : row) {
                    if (slot.isOccupiedTeachingSlot()) {
                        occupied++;
                    }
                }
            }
            assertTrue(occupied > 0, "HS-10-A timetable grid must be populated after clicking Generate");

            JTabbedPane mainTabs = findComponent(frame, JTabbedPane.class, 0);
            JTabbedPane workspaceTabs = findComponent(frame, JTabbedPane.class, 1);
            assertTrue(mainTabs != null && workspaceTabs != null, "Expected main and workspace JTabbedPanes");

            // Click through Section-Wise, Teacher-Wise, Free Slots, Swap+Undo
            @SuppressWarnings("unchecked")
            JComboBox<String> sectionCombo = findComboWithPrefix(workspaceTabs, "HS-10-A");
            assertTrue(sectionCombo != null && sectionCombo.getItemCount() == 6, "Section combo should list 6 sections");
            SwingUtilities.invokeAndWait(() -> sectionCombo.setSelectedIndex(2));

            SwingUtilities.invokeAndWait(() -> workspaceTabs.setSelectedIndex(1));
            @SuppressWarnings("unchecked")
            JComboBox<String> teacherCombo = findComboWithPrefix(workspaceTabs, "T01");
            assertTrue(teacherCombo != null && teacherCombo.getItemCount() == 8, "Teacher combo should list 8 teachers");
            SwingUtilities.invokeAndWait(() -> teacherCombo.setSelectedIndex(1));

            SwingUtilities.invokeAndWait(() -> workspaceTabs.setSelectedIndex(2));

            SwingUtilities.invokeAndWait(() -> {
                workspaceTabs.setSelectedIndex(0);
                sectionCombo.setSelectedIndex(0);
            });
            JTable sectionTable = findFirstTable(workspaceTabs);
            assertTrue(sectionTable != null && sectionTable.getRowCount() == 6, "Section table must show 6 days");

            int[] swapPair = findValidUiSwapPair(store, hsA);
            assertTrue(swapPair != null, "Should find a valid non-lab swap pair in HS-10-A");
            int r1 = swapPair[0], c1 = swapPair[1] + 1;
            int r2 = swapPair[2], c2 = swapPair[3] + 1;
            String origCode1 = hsA.getWeekAGrid()[r1][c1 - 1].getSubjectCode();
            String origCode2 = hsA.getWeekAGrid()[r2][c2 - 1].getSubjectCode();

            JButton swapBtn = findButton(frame, "Select & Swap Two Slots");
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

            assertEquals(origCode2, hsA.getWeekAGrid()[r1][c1 - 1].getSubjectCode(), "UI swap must move slot 2 into slot 1");
            assertEquals(origCode1, hsA.getWeekAGrid()[r2][c2 - 1].getSubjectCode(), "UI swap must move slot 1 into slot 2");

            JButton undoBtn = findButton(frame, "Undo (1)");
            assertTrue(undoBtn != null && undoBtn.isEnabled(), "Undo (1) button must be enabled after swap");
            SwingUtilities.invokeAndWait(undoBtn::doClick);

            assertEquals(origCode1, hsA.getWeekAGrid()[r1][c1 - 1].getSubjectCode(), "Undo button must restore slot 1");
            assertEquals(origCode2, hsA.getWeekAGrid()[r2][c2 - 1].getSubjectCode(), "Undo button must restore slot 2");

            // Click through every main tab: Teachers (1), Subjects (2), Classes & Sections (3), Reports (4), back to Timetable (0)
            for (int tabIdx : new int[]{1, 2, 3, 4, 0}) {
                final int idx = tabIdx;
                SwingUtilities.invokeAndWait(() -> mainTabs.setSelectedIndex(idx));
            }
            SwingUtilities.invokeAndWait(() -> mainTabs.setSelectedIndex(4));
            assertTrue(hasLabelContaining(mainTabs, "hrs"), "Reports tab must show average teacher hours");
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
    private static JComboBox findComboWithPrefix(Container root, String prefix) {
        for (Component c : root.getComponents()) {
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

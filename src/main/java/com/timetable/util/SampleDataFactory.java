package com.timetable.util;

import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Level;
import com.timetable.model.Subject;
import com.timetable.model.SubjectType;
import com.timetable.model.Teacher;
import com.timetable.model.TeacherSubject;
import com.timetable.model.TimetableConfig;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Provides two sample datasets:
 * 1) Feasible sample dataset: 10 teachers (each with distinct availability patterns),
 *    8 classes across High School (8th-10th), UG, and PG, and 12 subjects (KEY=6, Normal=4, Lab=2).
 * 2) Deliberately infeasible dataset demonstrating Step 3 availability shortage detection.
 */
public class SampleDataFactory {
    private SampleDataFactory() {
    }

    public static DataStore createSampleDataStore() {
        DataStore store = new DataStore();
        populateSampleData(store);
        return store;
    }

    public static DataStore createInfeasibleDataStore() {
        DataStore store = new DataStore();
        populateInfeasibleSampleData(store);
        return store;
    }

    public static void populateSampleData(DataStore store) {
        store.getTeachers().clear();
        store.getSubjects().clear();
        store.getClasses().clear();

        TimetableConfig cfg = new TimetableConfig();
        cfg.setWorkingDays(6);
        cfg.setTeachingPeriodsPerDay(6);
        cfg.setDayStartTime(LocalTime.of(9, 30));
        cfg.setPeriodLengthMinutes(60);
        cfg.setBreakAfterTeachingPeriod(2);
        cfg.setBreakDurationMinutes(20);
        cfg.setLunchAfterTeachingPeriod(4);
        cfg.setLunchDurationMinutes(40);
        cfg.setMorningPeriodCutoff(3);
        store.setConfig(cfg);

        // 12 Subjects: Key (base 4 + 2 = 6), Normal (4 / 2), Lab (2 consecutive)
        store.addOrUpdateSubject(Subject.create("MAT101", "Mathematics", SubjectType.KEY, 4));
        store.addOrUpdateSubject(Subject.create("SCI102", "Science", SubjectType.KEY, 4));
        store.addOrUpdateSubject(Subject.create("ENG103", "English", SubjectType.KEY, 4));
        store.addOrUpdateSubject(Subject.create("SOC104", "Social Studies", SubjectType.NORMAL, 4));
        store.addOrUpdateSubject(Subject.create("CSC201", "Data Structures", SubjectType.KEY, 4));
        store.addOrUpdateSubject(Subject.create("DBMS202", "Database Systems", SubjectType.NORMAL, 4));
        store.addOrUpdateSubject(Subject.create("COM203", "Business Economics", SubjectType.NORMAL, 4));
        store.addOrUpdateSubject(Subject.create("AIM301", "Machine Learning", SubjectType.KEY, 4));
        store.addOrUpdateSubject(Subject.create("CSL204", "Programming Lab", SubjectType.LAB, 2));
        store.addOrUpdateSubject(Subject.create("SCL105", "Science Lab", SubjectType.LAB, 2));
        store.addOrUpdateSubject(Subject.create("ELC302", "Cloud Computing", SubjectType.NORMAL, 4));
        store.addOrUpdateSubject(Subject.create("ELC303", "Technical Communication", SubjectType.NORMAL, 2));

        // 10 Teachers, each with a distinct availability pattern
        Teacher t01 = createTeacher(store, "T01", "Dr. Ananya Sharma", 5, List.of("MAT101"));
        t01.setAvailable(5, 6, false);
        t01.setAvailable(5, 7, false); // Unavailable Sat afternoon

        Teacher t02 = createTeacher(store, "T02", "Dr. Kavita Rao", 5, List.of("MAT101", "COM203", "ELC302"));
        t02.setAvailable(4, 0, false);
        t02.setAvailable(4, 1, false); // Unavailable Fri morning

        Teacher t03 = createTeacher(store, "T03", "Dr. Rajesh Kulkarni", 5, List.of("SCI102", "SCL105", "ELC302"));
        t03.setAvailable(2, 6, false);
        t03.setAvailable(2, 7, false); // Unavailable Wed afternoon

        Teacher t04 = createTeacher(store, "T04", "Mrs. Priya Menon", 5, List.of("SCI102", "SCL105"));
        t04.setAvailable(1, 0, false);
        t04.setAvailable(3, 7, false); // Unavailable Tue P1 & Thu P6

        Teacher t05 = createTeacher(store, "T05", "Ms. Meera Iyer", 5, List.of("ENG103", "ELC303"));
        t05.setAvailable(0, 0, false);
        t05.setAvailable(5, 6, false);
        t05.setAvailable(5, 7, false); // Unavailable Mon P1 & Sat afternoon

        Teacher t06 = createTeacher(store, "T06", "Mr. Rohan Deshmukh", 5, List.of("ENG103", "SOC104"));
        t06.setAvailable(2, 0, false);
        t06.setAvailable(2, 1, false); // Unavailable Wed morning

        Teacher t07 = createTeacher(store, "T07", "Prof. Vikram Nair", 5, List.of("CSC201", "CSL204", "ELC302"));
        t07.setAvailable(0, 0, false);
        t07.setAvailable(4, 7, false); // Unavailable Mon P1 & Fri P6

        Teacher t08 = createTeacher(store, "T08", "Prof. Siddharth Bose", 5, List.of("CSC201", "CSL204"));
        t08.setAvailable(5, 0, false);
        t08.setAvailable(5, 1, false); // Unavailable Sat morning

        Teacher t09 = createTeacher(store, "T09", "Dr. Neha Kapoor", 5, List.of("AIM301", "DBMS202"));
        t09.setAvailable(1, 6, false);
        t09.setAvailable(1, 7, false); // Unavailable Tue afternoon

        Teacher t10 = createTeacher(store, "T10", "Mr. Arjun Verma", 5, List.of("COM203", "DBMS202", "ELC303"));
        t10.setAvailable(3, 0, false);
        t10.setAvailable(3, 1, false); // Unavailable Thu morning

        store.addOrUpdateTeacher(t01);
        store.addOrUpdateTeacher(t02);
        store.addOrUpdateTeacher(t03);
        store.addOrUpdateTeacher(t04);
        store.addOrUpdateTeacher(t05);
        store.addOrUpdateTeacher(t06);
        store.addOrUpdateTeacher(t07);
        store.addOrUpdateTeacher(t08);
        store.addOrUpdateTeacher(t09);
        store.addOrUpdateTeacher(t10);

        // 8 Classes across 3 levels (High School 8th-10th, UG, PG)
        ClassSection hs8A = new ClassSection("HS-8-A", Level.HIGH_SCHOOL, 8, "A", "8th Std A");
        hs8A.assignSubject("MAT101", "T02");
        hs8A.assignSubject("SCI102", "T03");
        hs8A.assignSubject("ENG103", "T05");
        hs8A.assignSubject("SOC104", "T06");
        hs8A.assignSubject("SCL105", "T04");

        ClassSection hs9A = new ClassSection("HS-9-A", Level.HIGH_SCHOOL, 9, "A", "9th Std A");
        hs9A.assignSubject("MAT101", "T02");
        hs9A.assignSubject("SCI102", "T04");
        hs9A.assignSubject("ENG103", "T05");
        hs9A.assignSubject("SOC104", "T06");
        hs9A.assignSubject("SCL105", "T04");

        ClassSection hs10A = new ClassSection("HS-10-A", Level.HIGH_SCHOOL, 10, "A", "10th Std A");
        hs10A.assignSubject("MAT101", "T01");
        hs10A.assignSubject("SCI102", "T03");
        hs10A.assignSubject("ENG103", "T05");
        hs10A.assignSubject("SOC104", "T06");
        hs10A.assignSubject("SCL105", "T03");
        hs10A.assignSubject("CSL204", "T08");

        ClassSection hs10B = new ClassSection("HS-10-B", Level.HIGH_SCHOOL, 10, "B", "10th Std B");
        hs10B.assignSubject("MAT101", "T01");
        hs10B.assignSubject("SCI102", "T04");
        hs10B.assignSubject("ENG103", "T06");
        hs10B.assignSubject("SOC104", "T06");
        hs10B.assignSubject("SCL105", "T04");
        hs10B.assignSubject("CSL204", "T08");

        ClassSection ug1A = new ClassSection("UG-1-A", Level.UG, 1, "A", "UG 1st Year CSE A");
        ug1A.assignSubject("CSC201", "T07");
        ug1A.assignSubject("MAT101", "T01");
        ug1A.assignSubject("DBMS202", "T09");
        ug1A.assignSubject("COM203", "T02");
        ug1A.assignSubject("CSL204", "T07");
        ug1A.assignSubject("ELC303", "T05");

        ClassSection ug2A = new ClassSection("UG-2-A", Level.UG, 2, "A", "UG 2nd Year CSE A");
        ug2A.assignSubject("CSC201", "T08");
        ug2A.assignSubject("DBMS202", "T09");
        ug2A.assignSubject("COM203", "T10");
        ug2A.assignSubject("CSL204", "T08");
        ug2A.assignSubject("ELC302", "T03");
        ug2A.assignSubject("ELC303", "T10");

        ClassSection pg1A = new ClassSection("PG-1-A", Level.PG, 1, "A", "PG 1st Year MCA A");
        pg1A.assignSubject("AIM301", "T09");
        pg1A.assignSubject("CSC201", "T07");
        pg1A.assignSubject("DBMS202", "T10");
        pg1A.assignSubject("CSL204", "T07");
        pg1A.assignSubject("ELC302", "T02");

        ClassSection pg2A = new ClassSection("PG-2-A", Level.PG, 2, "A", "PG 2nd Year MCA A");
        pg2A.assignSubject("AIM301", "T09");
        pg2A.assignSubject("DBMS202", "T10");
        pg2A.assignSubject("COM203", "T10");
        pg2A.assignSubject("CSL204", "T08");
        pg2A.assignSubject("ELC302", "T07");
        pg2A.assignSubject("ELC303", "T10");

        store.addOrUpdateClass(hs8A);
        store.addOrUpdateClass(hs9A);
        store.addOrUpdateClass(hs10A);
        store.addOrUpdateClass(hs10B);
        store.addOrUpdateClass(ug1A);
        store.addOrUpdateClass(ug2A);
        store.addOrUpdateClass(pg1A);
        store.addOrUpdateClass(pg2A);

        for (ClassSection cls : store.getClassesArray()) {
            cls.initEmptyGrid(cfg.getWorkingDays(), cfg.getPeriodsPerDay(),
                    cfg.getBreakPeriodIndex(), cfg.getLunchPeriodIndex());
        }
        store.syncArrays();
    }

    private static Teacher createTeacher(DataStore store, String id, String name, int maxPerDay, List<String> codes) {
        List<TeacherSubject> entries = new ArrayList<>();
        for (String code : codes) {
            Subject sub = store.findSubjectByCode(code);
            entries.add(new TeacherSubject(code, sub != null ? sub.getName() : code));
        }
        return Teacher.withSubjectEntries(id, name, maxPerDay, entries);
    }

    /**
     * Deliberately infeasible sample dataset to demonstrate Step 3 availability checks:
     * T01 requires 18 periods but is available for only 12; T06 requires 22 but is available for only 16.
     */
    public static void populateInfeasibleSampleData(DataStore store) {
        populateSampleData(store);
        TimetableConfig cfg = store.getConfig();

        Teacher t01 = store.findTeacherById("T01"); // Needs 18
        if (t01 != null) {
            t01.markDayUnavailable(0, cfg.getPeriodsPerDay());
            t01.markDayUnavailable(1, cfg.getPeriodsPerDay());
            t01.markDayUnavailable(2, cfg.getPeriodsPerDay());
            t01.markDayUnavailable(3, cfg.getPeriodsPerDay()); // Only Fri & Sat left = 10 slots
        }

        Teacher t06 = store.findTeacherById("T06"); // Needs 22
        if (t06 != null) {
            t06.markDayUnavailable(0, cfg.getPeriodsPerDay());
            t06.markDayUnavailable(1, cfg.getPeriodsPerDay());
            t06.markDayUnavailable(2, cfg.getPeriodsPerDay()); // Only Thu, Fri, Sat left = 18 slots (max 15)
        }
        store.syncArrays();
    }
}

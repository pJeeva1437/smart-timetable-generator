package com.timetable.util;

import com.timetable.model.DataStore;
import com.timetable.model.Department;
import com.timetable.model.Holiday;
import com.timetable.model.SchoolLevel;
import com.timetable.model.Section;
import com.timetable.model.Subject;
import com.timetable.model.SubjectType;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;
import com.timetable.model.WeekParity;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Populates a complete, feasible sample dataset:
 * - 10 teachers (several teaching 2-3 different standards across HS, UG, PG)
 * - 3 levels (High School 8th-10th, UG, PG)
 * - 8 sections (8th Std A, 9th Std A, 10th Std A, 10th Std B, UG 1st/2nd Yr, PG 1st/2nd Yr)
 * - 12 subjects (key subjects Maths/Science/English/CS/ML = 6 periods, normal = 4, labs = 3 as 2+1)
 */
public class SampleDataFactory {
    private SampleDataFactory() {
    }

    public static DataStore createSampleDataStore() {
        DataStore store = new DataStore();
        populateSampleData(store);
        return store;
    }

    public static void populateSampleData(DataStore store) {
        store.getTeachers().clear();
        store.getSubjects().clear();
        store.getSections().clear();
        store.getHolidays().clear();
        store.getSubstitutionOverrides().clear();

        TimetableConfig cfg = new TimetableConfig();
        cfg.setWorkingDays(6);
        cfg.setTeachingPeriodsPerDay(6);
        cfg.setDayStartTime(LocalTime.of(9, 30));
        cfg.setPeriodLengthMinutes(60);
        cfg.setBreakAfterTeachingPeriod(2);
        cfg.setBreakDurationMinutes(20);
        cfg.setLunchAfterTeachingPeriod(4);
        cfg.setLunchDurationMinutes(40);
        cfg.setMorningPeriodCutoff(3); // P1 (09:30), P2 (10:30), P3 (11:50)
        cfg.setAlternatingWeeksEnabled(false);
        cfg.setSemesterStartDate(LocalDate.of(2026, 1, 5));
        store.setConfig(cfg);

        // 12 Subjects:
        // Key Core = 6 periods/wk (base 4 + 2), Normal Core = 4 periods/wk, Lab = 3 periods/wk (2 consecutive + 1)
        store.addOrUpdateSubject(Subject.create("MAT101", "Mathematics", SubjectType.CORE, Department.MATHEMATICS, 4, true, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("SCI102", "Science", SubjectType.CORE, Department.PHYSICS, 4, true, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("ENG103", "English", SubjectType.CORE, Department.ENGLISH, 4, true, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("SOC104", "Social Studies", SubjectType.CORE, Department.HUMANITIES, 4, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("CSC201", "Data Structures & Algorithms", SubjectType.CORE, Department.COMPUTER_SCIENCE, 4, true, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("DBMS202", "Database Systems", SubjectType.CORE, Department.COMPUTER_SCIENCE, 4, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("COM203", "Business Economics", SubjectType.CORE, Department.COMMERCE, 4, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("AIM301", "Machine Learning", SubjectType.CORE, Department.COMPUTER_SCIENCE, 4, true, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("CSL204", "Programming Lab", SubjectType.LAB, Department.COMPUTER_SCIENCE, 3, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("SCL105", "Science Lab", SubjectType.LAB, Department.CHEMISTRY, 3, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("ELC302", "Cloud Computing", SubjectType.ELECTIVE, Department.ELECTRONICS, 3, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("ELC303", "Technical Communication", SubjectType.ELECTIVE, Department.HUMANITIES, 2, false, WeekParity.EVERY_WEEK));

        // 10 Teachers across departments (each max 5 periods/day = 30 slots/wk; assigned 18-22 hrs/wk)
        Teacher t01 = new Teacher("T01", "Dr. Ananya Sharma", Department.MATHEMATICS, 5, List.of("MAT101"));
        t01.setUnavailable(5, 7, true); // Sat P6 (15:30-16:30)

        Teacher t02 = new Teacher("T02", "Dr. Kavita Rao", Department.MATHEMATICS, 5, List.of("MAT101", "COM203", "ELC302"));
        t02.setUnavailable(0, 7, true); // Mon P6

        Teacher t03 = new Teacher("T03", "Dr. Rajesh Kulkarni", Department.PHYSICS, 5, List.of("SCI102", "SCL105", "ELC302"));
        t03.setUnavailable(4, 7, true); // Fri P6

        Teacher t04 = new Teacher("T04", "Mrs. Priya Menon", Department.CHEMISTRY, 5, List.of("SCI102", "SCL105"));
        t04.setUnavailable(1, 0, true); // Tue P1

        Teacher t05 = new Teacher("T05", "Ms. Meera Iyer", Department.ENGLISH, 5, List.of("ENG103", "ELC303"));
        t05.setUnavailable(2, 6, true); // Wed P5

        Teacher t06 = new Teacher("T06", "Mr. Rohan Deshmukh", Department.HUMANITIES, 5, List.of("ENG103", "SOC104"));
        t06.setUnavailable(3, 7, true); // Thu P6

        Teacher t07 = new Teacher("T07", "Prof. Vikram Nair", Department.COMPUTER_SCIENCE, 5, List.of("CSC201", "CSL204", "ELC302"));
        t07.setUnavailable(0, 0, true); // Mon P1

        Teacher t08 = new Teacher("T08", "Prof. Siddharth Bose", Department.COMPUTER_SCIENCE, 5, List.of("CSC201", "CSL204"));
        t08.setUnavailable(5, 0, true); // Sat P1

        Teacher t09 = new Teacher("T09", "Dr. Neha Kapoor", Department.COMPUTER_SCIENCE, 5, List.of("AIM301", "DBMS202"));
        t09.setUnavailable(1, 7, true); // Tue P6

        Teacher t10 = new Teacher("T10", "Mr. Arjun Verma", Department.COMMERCE, 5, List.of("COM203", "DBMS202", "ELC303"));
        t10.setUnavailable(4, 0, true); // Fri P1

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

        // 8 Sections across 3 levels (High School 8th-10th, UG, PG)
        Section hs8A = new Section("HS-8-A", SchoolLevel.HIGH_SCHOOL, 8, "A", "8th Std A");
        hs8A.assignSubject("MAT101", "T02");
        hs8A.assignSubject("SCI102", "T03");
        hs8A.assignSubject("ENG103", "T05");
        hs8A.assignSubject("SOC104", "T06");
        hs8A.assignSubject("SCL105", "T04");

        Section hs9A = new Section("HS-9-A", SchoolLevel.HIGH_SCHOOL, 9, "A", "9th Std A");
        hs9A.assignSubject("MAT101", "T02");
        hs9A.assignSubject("SCI102", "T04");
        hs9A.assignSubject("ENG103", "T05");
        hs9A.assignSubject("SOC104", "T06");
        hs9A.assignSubject("SCL105", "T04");

        Section hs10A = new Section("HS-10-A", SchoolLevel.HIGH_SCHOOL, 10, "A", "10th Std A");
        hs10A.assignSubject("MAT101", "T01");
        hs10A.assignSubject("SCI102", "T03");
        hs10A.assignSubject("ENG103", "T05");
        hs10A.assignSubject("SOC104", "T06");
        hs10A.assignSubject("SCL105", "T03");
        hs10A.assignSubject("CSL204", "T08");

        Section hs10B = new Section("HS-10-B", SchoolLevel.HIGH_SCHOOL, 10, "B", "10th Std B");
        hs10B.assignSubject("MAT101", "T01");
        hs10B.assignSubject("SCI102", "T04");
        hs10B.assignSubject("ENG103", "T06");
        hs10B.assignSubject("SOC104", "T06");
        hs10B.assignSubject("SCL105", "T04");
        hs10B.assignSubject("CSL204", "T08");

        Section ug1A = new Section("UG-1-A", SchoolLevel.UG, 1, "A", "UG 1st Year CSE A");
        ug1A.assignSubject("CSC201", "T07");
        ug1A.assignSubject("MAT101", "T01");
        ug1A.assignSubject("DBMS202", "T09");
        ug1A.assignSubject("COM203", "T02");
        ug1A.assignSubject("CSL204", "T07");
        ug1A.assignSubject("ELC303", "T05");

        Section ug2A = new Section("UG-2-A", SchoolLevel.UG, 2, "A", "UG 2nd Year CSE A");
        ug2A.assignSubject("CSC201", "T08");
        ug2A.assignSubject("DBMS202", "T09");
        ug2A.assignSubject("COM203", "T10");
        ug2A.assignSubject("CSL204", "T08");
        ug2A.assignSubject("ELC302", "T03");
        ug2A.assignSubject("ELC303", "T10");

        Section pg1A = new Section("PG-1-A", SchoolLevel.PG, 1, "A", "PG 1st Year MCA A");
        pg1A.assignSubject("AIM301", "T09");
        pg1A.assignSubject("CSC201", "T07");
        pg1A.assignSubject("DBMS202", "T10");
        pg1A.assignSubject("CSL204", "T07");
        pg1A.assignSubject("ELC302", "T02");

        Section pg2A = new Section("PG-2-A", SchoolLevel.PG, 2, "A", "PG 2nd Year MCA A");
        pg2A.assignSubject("AIM301", "T09");
        pg2A.assignSubject("DBMS202", "T10");
        pg2A.assignSubject("COM203", "T10");
        pg2A.assignSubject("CSL204", "T08");
        pg2A.assignSubject("ELC302", "T07");
        pg2A.assignSubject("ELC303", "T10");

        store.addOrUpdateSection(hs8A);
        store.addOrUpdateSection(hs9A);
        store.addOrUpdateSection(hs10A);
        store.addOrUpdateSection(hs10B);
        store.addOrUpdateSection(ug1A);
        store.addOrUpdateSection(ug2A);
        store.addOrUpdateSection(pg1A);
        store.addOrUpdateSection(pg2A);

        for (Section sec : store.getSectionsArray()) {
            sec.initEmptyGrids(cfg.getWorkingDays(), cfg.getPeriodsPerDay(),
                    cfg.getBreakPeriodIndex(), cfg.getLunchPeriodIndex());
        }

        store.getHolidays().add(new Holiday(LocalDate.of(2026, 1, 26), "Republic Day"));
        store.syncArrays();
    }
}

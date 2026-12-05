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
import java.util.List;

/**
 * Populates a complete, realistic sample dataset:
 * - 8 teachers (teaching across High School, UG, and PG with unavailability constraints)
 * - 10 subjects (CORE, LAB, ELECTIVE; key subjects & rotating Week A/B subjects)
 * - 6 sections across 3 SchoolLevels (HIGH_SCHOOL, UG, PG)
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
        cfg.setPeriodsPerDay(8);
        cfg.setBreakPeriodIndex(2); // P3 = Break
        cfg.setLunchPeriodIndex(5); // P6 = Lunch
        cfg.setMorningPeriodCutoff(3);
        cfg.setAlternatingWeeksEnabled(false);
        cfg.setSemesterStartDate(LocalDate.of(2026, 1, 5));
        store.setConfig(cfg);

        // 10 Subjects (Core, Key Core, Lab, Elective; some with Week A/B parity for alternating weeks)
        store.addOrUpdateSubject(Subject.create("MAT101", "Mathematics", SubjectType.CORE, Department.MATHEMATICS, 4, true, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("ENG102", "English Literature", SubjectType.CORE, Department.ENGLISH, 4, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("PHY103", "Physics", SubjectType.CORE, Department.PHYSICS, 4, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("CHM104", "Chemistry", SubjectType.CORE, Department.CHEMISTRY, 4, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("CSC201", "Data Structures", SubjectType.CORE, Department.COMPUTER_SCIENCE, 4, true, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("COM202", "Financial Accounting", SubjectType.CORE, Department.COMMERCE, 4, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("CSL203", "Programming Lab", SubjectType.LAB, Department.COMPUTER_SCIENCE, 2, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("PHL105", "Physics Lab", SubjectType.LAB, Department.PHYSICS, 2, false, WeekParity.WEEK_A));
        store.addOrUpdateSubject(Subject.create("ELC301", "Business Analytics", SubjectType.ELECTIVE, Department.COMMERCE, 3, false, WeekParity.EVERY_WEEK));
        store.addOrUpdateSubject(Subject.create("ELC302", "AI & Ethics Seminar", SubjectType.ELECTIVE, Department.HUMANITIES, 2, false, WeekParity.WEEK_B));

        // 8 Teachers across departments with realistic unavailability slots
        Teacher t01 = new Teacher("T01", "Dr. Ananya Sharma", Department.MATHEMATICS, 5, List.of("MAT101", "ELC301"));
        t01.setUnavailable(5, 7, true); // Sat P8 unavailable

        Teacher t02 = new Teacher("T02", "Prof. Vikram Nair", Department.COMPUTER_SCIENCE, 5, List.of("CSC201", "CSL203"));
        t02.setUnavailable(0, 0, true); // Mon P1 unavailable

        Teacher t03 = new Teacher("T03", "Ms. Meera Iyer", Department.ENGLISH, 5, List.of("ENG102", "ELC302"));
        t03.setUnavailable(2, 6, true); // Wed P7 unavailable

        Teacher t04 = new Teacher("T04", "Dr. Rajesh Kulkarni", Department.PHYSICS, 5, List.of("PHY103", "PHL105"));
        t04.setUnavailable(4, 7, true); // Fri P8 unavailable

        Teacher t05 = new Teacher("T05", "Mrs. Priya Menon", Department.CHEMISTRY, 5, List.of("CHM104", "PHL105"));
        t05.setUnavailable(1, 0, true); // Tue P1 unavailable

        Teacher t06 = new Teacher("T06", "Mr. Arjun Verma", Department.COMMERCE, 5, List.of("COM202", "ELC301"));
        t06.setUnavailable(3, 7, true); // Thu P8 unavailable

        Teacher t07 = new Teacher("T07", "Dr. Kavita Rao", Department.MATHEMATICS, 5, List.of("MAT101", "CSC201"));
        t07.setUnavailable(0, 7, true); // Mon P8 unavailable

        Teacher t08 = new Teacher("T08", "Prof. Siddharth Bose", Department.COMPUTER_SCIENCE, 5, List.of("CSL203", "CSC201", "ELC302"));
        t08.setUnavailable(5, 0, true); // Sat P1 unavailable

        store.addOrUpdateTeacher(t01);
        store.addOrUpdateTeacher(t02);
        store.addOrUpdateTeacher(t03);
        store.addOrUpdateTeacher(t04);
        store.addOrUpdateTeacher(t05);
        store.addOrUpdateTeacher(t06);
        store.addOrUpdateTeacher(t07);
        store.addOrUpdateTeacher(t08);

        // 6 Sections spanning 3 levels: HIGH_SCHOOL, UG, PG
        Section hsA = new Section("HS-10-A", SchoolLevel.HIGH_SCHOOL, 10, "A");
        hsA.assignSubject("MAT101", "T01");
        hsA.assignSubject("ENG102", "T03");
        hsA.assignSubject("PHY103", "T04");
        hsA.assignSubject("CHM104", "T05");
        hsA.assignSubject("CSL203", "T02");
        hsA.assignSubject("PHL105", "T04");

        Section hsB = new Section("HS-10-B", SchoolLevel.HIGH_SCHOOL, 10, "B");
        hsB.assignSubject("MAT101", "T07");
        hsB.assignSubject("ENG102", "T03");
        hsB.assignSubject("PHY103", "T04");
        hsB.assignSubject("CHM104", "T05");
        hsB.assignSubject("CSL203", "T08");
        hsB.assignSubject("PHL105", "T05");

        Section ugA = new Section("UG-1-A", SchoolLevel.UG, 1, "A");
        ugA.assignSubject("MAT101", "T01");
        ugA.assignSubject("CSC201", "T02");
        ugA.assignSubject("CSL203", "T02");
        ugA.assignSubject("COM202", "T06");
        ugA.assignSubject("ENG102", "T03");
        ugA.assignSubject("ELC301", "T06");

        Section ugB = new Section("UG-1-B", SchoolLevel.UG, 1, "B");
        ugB.assignSubject("MAT101", "T07");
        ugB.assignSubject("CSC201", "T08");
        ugB.assignSubject("CSL203", "T08");
        ugB.assignSubject("COM202", "T06");
        ugB.assignSubject("ENG102", "T03");
        ugB.assignSubject("ELC302", "T03");

        Section pgA = new Section("PG-1-A", SchoolLevel.PG, 1, "A");
        pgA.assignSubject("CSC201", "T02");
        pgA.assignSubject("CSL203", "T02");
        pgA.assignSubject("MAT101", "T01");
        pgA.assignSubject("ELC301", "T06");
        pgA.assignSubject("ELC302", "T08");

        Section pgB = new Section("PG-2-A", SchoolLevel.PG, 2, "A");
        pgB.assignSubject("CSC201", "T07");
        pgB.assignSubject("CSL203", "T08");
        pgB.assignSubject("COM202", "T06");
        pgB.assignSubject("ELC301", "T01");
        pgB.assignSubject("ELC302", "T08");
        pgB.assignSubject("PHY103", "T04");

        store.addOrUpdateSection(hsA);
        store.addOrUpdateSection(hsB);
        store.addOrUpdateSection(ugA);
        store.addOrUpdateSection(ugB);
        store.addOrUpdateSection(pgA);
        store.addOrUpdateSection(pgB);

        for (Section sec : store.getSectionsArray()) {
            sec.initEmptyGrids(cfg.getWorkingDays(), cfg.getPeriodsPerDay(),
                    cfg.getBreakPeriodIndex(), cfg.getLunchPeriodIndex());
        }

        // Sample holiday
        store.getHolidays().add(new Holiday(LocalDate.of(2026, 1, 26), "Republic Day"));
        store.syncArrays();
    }
}

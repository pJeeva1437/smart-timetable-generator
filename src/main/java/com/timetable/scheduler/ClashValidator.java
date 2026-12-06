package com.timetable.scheduler;

import com.timetable.exceptions.ClassClashException;
import com.timetable.exceptions.OverloadedTeacherException;
import com.timetable.exceptions.TeacherClashException;
import com.timetable.exceptions.TeacherUnavailableException;
import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Slot;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * OOP CONCEPT: Custom Exceptions with try / catch / throw / finally.
 * Validates placements and swaps against:
 * 1) ClassClashException (occupied, break/lunch, or lab block split)
 * 2) TeacherUnavailableException (teacher not available in that slot)
 * 3) TeacherClashException (teacher busy in another class at same time)
 * 4) OverloadedTeacherException (exceeding maxPeriodsPerDay)
 * Releases lock and records audit logs in the finally block.
 */
public class ClashValidator {
    private static final ReentrantLock VALIDATION_LOCK = new ReentrantLock();
    private static final List<String> VALIDATION_LOG = new ArrayList<>();

    private ClashValidator() {
    }

    public static List<String> getValidationLog() {
        return new ArrayList<>(VALIDATION_LOG);
    }

    public static void validateSlotAssignment(DataStore store,
                                              ClassSection targetClass,
                                              int dayIdx,
                                              int periodIdx,
                                              String teacherId,
                                              boolean allowOverwriteTargetClass)
            throws ClassClashException, TeacherUnavailableException, TeacherClashException, OverloadedTeacherException {

        VALIDATION_LOCK.lock();
        String outcome = "OK";
        try {
            TimetableConfig config = store.getConfig();
            Day day = Day.activeDays(config.getWorkingDays())[dayIdx];
            Slot[][] grid = targetClass.getTimetableGrid();

            if (grid == null || dayIdx < 0 || dayIdx >= grid.length
                    || periodIdx < 0 || periodIdx >= grid[dayIdx].length) {
                outcome = "ClassClashException (out of bounds)";
                throw new ClassClashException(
                        "Invalid timetable coordinates for class " + targetClass.getStandardLabel(),
                        targetClass.getId(), day, periodIdx);
            }

            Slot targetSlot = grid[dayIdx][periodIdx];
            if (targetSlot != null && targetSlot.isBreakOrLunch()) {
                outcome = "ClassClashException (break/lunch)";
                throw new ClassClashException(
                        "Cannot schedule into " + config.getPeriodHeader(periodIdx) + " (" + day.getShortName() + ").",
                        targetClass.getId(), day, periodIdx);
            }

            if (!allowOverwriteTargetClass && targetSlot != null && targetSlot.isOccupiedTeachingSlot()) {
                outcome = "ClassClashException (occupied)";
                throw new ClassClashException(
                        "Class " + targetClass.getStandardLabel() + " already has "
                                + targetSlot.getSubjectName() + " at " + day.getShortName()
                                + " " + config.getSlotShortName(periodIdx) + ".",
                        targetClass.getId(), day, periodIdx);
            }

            if (teacherId != null && !teacherId.isBlank()) {
                Teacher teacher = store.findTeacherById(teacherId);
                if (teacher != null) {
                    if (!teacher.isAvailable(dayIdx, periodIdx)) {
                        outcome = "TeacherUnavailableException";
                        throw new TeacherUnavailableException(
                                "Teacher " + teacher.getName() + " (" + teacher.getId()
                                        + ") is NOT available on " + day.getDisplayName()
                                        + " " + config.getPeriodHeader(periodIdx) + ".",
                                teacher.getId(), day, periodIdx);
                    }

                    for (ClassSection other : store.getClassesArray()) {
                        if (other.getId().equalsIgnoreCase(targetClass.getId())) {
                            continue;
                        }
                        Slot[][] otherGrid = other.getTimetableGrid();
                        if (otherGrid != null && dayIdx < otherGrid.length && periodIdx < otherGrid[dayIdx].length) {
                            Slot otherSlot = otherGrid[dayIdx][periodIdx];
                            if (otherSlot != null && otherSlot.isOccupiedTeachingSlot()
                                    && teacher.getId().equalsIgnoreCase(otherSlot.getTeacherId())) {
                                outcome = "TeacherClashException (busy in " + other.getId() + ")";
                                throw new TeacherClashException(
                                        "Teacher Clash: " + teacher.getName() + " is already teaching "
                                                + otherSlot.getSubjectName() + " in " + other.getStandardLabel()
                                                + " on " + day.getDisplayName() + " " + config.getPeriodHeader(periodIdx) + ".",
                                        teacher.getId(), other.getId(), day, periodIdx);
                            }
                        }
                    }

                    int dayLoad = countTeacherPeriodsOnDay(store, teacher.getId(), dayIdx);
                    if (allowOverwriteTargetClass && targetSlot != null && targetSlot.isOccupiedTeachingSlot()
                            && teacher.getId().equalsIgnoreCase(targetSlot.getTeacherId())) {
                        dayLoad--;
                    }
                    if (dayLoad + 1 > teacher.getMaxPeriodsPerDay()) {
                        outcome = "OverloadedTeacherException";
                        throw new OverloadedTeacherException(
                                "Overload: Teacher " + teacher.getName() + " would have "
                                        + (dayLoad + 1) + " periods on " + day.getDisplayName()
                                        + " (max " + teacher.getMaxPeriodsPerDay() + ").",
                                teacher.getId(), day, dayLoad + 1, teacher.getMaxPeriodsPerDay());
                    }
                }
            }
        } finally {
            VALIDATION_LOG.add("Validate " + targetClass.getId() + " D" + dayIdx + "P" + periodIdx + " -> " + outcome);
            if (VALIDATION_LOG.size() > 200) {
                VALIDATION_LOG.remove(0);
            }
            VALIDATION_LOCK.unlock();
        }
    }

    public static void validateSwap(DataStore store,
                                    ClassSection cls,
                                    int d1, int p1,
                                    int d2, int p2)
            throws ClassClashException, TeacherUnavailableException, TeacherClashException, OverloadedTeacherException {

        VALIDATION_LOCK.lock();
        String auditStatus = "SWAP_VALID";
        try {
            if (d1 == d2 && p1 == p2) {
                auditStatus = "NO_OP_SAME_SLOT";
                throw new ClassClashException("Please select two different slots to swap.",
                        cls.getId(), Day.values()[d1], p1);
            }

            Slot[][] grid = cls.getTimetableGrid();
            Slot s1 = grid[d1][p1];
            Slot s2 = grid[d2][p2];

            Day day1 = Day.values()[d1];
            Day day2 = Day.values()[d2];

            if (s1.isBreakOrLunch() || s2.isBreakOrLunch()) {
                auditStatus = "BREAK_LUNCH_CONFLICT";
                throw new ClassClashException("Cannot swap a BREAK or LUNCH slot.",
                        cls.getId(), s1.isBreakOrLunch() ? day1 : day2, s1.isBreakOrLunch() ? p1 : p2);
            }

            if (s1.getLabPart() > 0 || s2.getLabPart() > 0) {
                boolean adjacentLabPair = (d1 == d2 && Math.abs(p1 - p2) == 1
                        && s1.getLabPart() > 0 && s2.getLabPart() > 0
                        && s1.getSubjectCode().equals(s2.getSubjectCode()));
                if (!adjacentLabPair) {
                    auditStatus = "LAB_BLOCK_SPLIT_CONFLICT";
                    throw new ClassClashException(
                            "Cannot split a 2-period consecutive lab session ("
                                    + (s1.getLabPart() > 0 ? s1.getSubjectName() : s2.getSubjectName())
                                    + "). Swap non-lab periods or regenerate.",
                            cls.getId(), s1.getLabPart() > 0 ? day1 : day2, s1.getLabPart() > 0 ? p1 : p2);
                }
            }

            if (s1.isOccupiedTeachingSlot()) {
                validateSingleTeacherMove(store, cls, s1.getTeacherId(), d1, d2, p2, s2);
            }
            if (s2.isOccupiedTeachingSlot()) {
                validateSingleTeacherMove(store, cls, s2.getTeacherId(), d2, d1, p1, s1);
            }
        } catch (ClassClashException | TeacherUnavailableException | TeacherClashException | OverloadedTeacherException ex) {
            auditStatus = "REJECTED: " + ex.getClass().getSimpleName();
            throw ex;
        } finally {
            VALIDATION_LOG.add("Swap [" + cls.getId() + " (" + d1 + "," + p1 + ")<->(" + d2 + "," + p2 + ")]: " + auditStatus);
            if (VALIDATION_LOG.size() > 200) {
                VALIDATION_LOG.remove(0);
            }
            VALIDATION_LOCK.unlock();
        }
    }

    private static void validateSingleTeacherMove(DataStore store,
                                                  ClassSection cls,
                                                  String teacherId,
                                                  int fromDay,
                                                  int toDay,
                                                  int toPeriod,
                                                  Slot displacedSlotAtTarget)
            throws TeacherUnavailableException, TeacherClashException, OverloadedTeacherException {

        if (teacherId == null || teacherId.isBlank()) {
            return;
        }
        Teacher teacher = store.findTeacherById(teacherId);
        if (teacher == null) {
            return;
        }
        TimetableConfig cfg = store.getConfig();
        Day targetDay = Day.values()[toDay];

        if (!teacher.isAvailable(toDay, toPeriod)) {
            throw new TeacherUnavailableException(
                    "Not Available: Teacher " + teacher.getName() + " is not available on "
                            + targetDay.getDisplayName() + " " + cfg.getPeriodHeader(toPeriod) + ".",
                    teacher.getId(), targetDay, toPeriod);
        }

        for (ClassSection other : store.getClassesArray()) {
            if (other.getId().equalsIgnoreCase(cls.getId())) {
                continue;
            }
            Slot[][] otherGrid = other.getTimetableGrid();
            if (otherGrid != null && toDay < otherGrid.length && toPeriod < otherGrid[toDay].length) {
                Slot otherSlot = otherGrid[toDay][toPeriod];
                if (otherSlot != null && otherSlot.isOccupiedTeachingSlot()
                        && teacher.getId().equalsIgnoreCase(otherSlot.getTeacherId())) {
                    throw new TeacherClashException(
                            "Teacher Clash: " + teacher.getName() + " is already teaching "
                                    + otherSlot.getSubjectName() + " in " + other.getStandardLabel()
                                    + " at " + targetDay.getShortName() + " " + cfg.getPeriodHeader(toPeriod) + ".",
                            teacher.getId(), other.getId(), targetDay, toPeriod);
                }
            }
        }

        if (fromDay != toDay) {
            boolean sameTeacherWasAtTarget = displacedSlotAtTarget != null
                    && displacedSlotAtTarget.isOccupiedTeachingSlot()
                    && teacher.getId().equalsIgnoreCase(displacedSlotAtTarget.getTeacherId());
            if (!sameTeacherWasAtTarget) {
                int currentTargetDayLoad = countTeacherPeriodsOnDay(store, teacher.getId(), toDay);
                if (currentTargetDayLoad + 1 > teacher.getMaxPeriodsPerDay()) {
                    throw new OverloadedTeacherException(
                            "Teacher Overload: Moving " + teacher.getName() + " to "
                                    + targetDay.getDisplayName() + " gives "
                                    + (currentTargetDayLoad + 1) + " periods (max "
                                    + teacher.getMaxPeriodsPerDay() + ").",
                            teacher.getId(), targetDay, currentTargetDayLoad + 1, teacher.getMaxPeriodsPerDay());
                }
            }
        }
    }

    public static int countTeacherPeriodsOnDay(DataStore store, String teacherId, int dayIdx) {
        if (teacherId == null || teacherId.isBlank()) {
            return 0;
        }
        int count = 0;
        for (ClassSection cls : store.getClassesArray()) {
            Slot[][] grid = cls.getTimetableGrid();
            if (grid != null && dayIdx >= 0 && dayIdx < grid.length) {
                for (int p = 0; p < grid[dayIdx].length; p++) {
                    Slot slot = grid[dayIdx][p];
                    if (slot != null && slot.isOccupiedTeachingSlot()
                            && teacherId.equalsIgnoreCase(slot.getTeacherId())) {
                        count++;
                    }
                }
            }
        }
        return count;
    }
}

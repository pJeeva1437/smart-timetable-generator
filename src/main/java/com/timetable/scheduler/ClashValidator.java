package com.timetable.scheduler;

import com.timetable.exceptions.OverloadedTeacherException;
import com.timetable.exceptions.SectionClashException;
import com.timetable.exceptions.TeacherClashException;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Section;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;
import com.timetable.model.TimetableSlot;
import com.timetable.model.WeekParity;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * OOP CONCEPT: Custom Exceptions with try / catch / throw / finally.
 * Validates timetable placements and manual swaps against:
 * 1) SectionClashException (slot occupied, break/lunch, or lab block split)
 * 2) TeacherClashException (teacher busy in another section or unavailable)
 * 3) OverloadedTeacherException (teacher exceeds maxPeriodsPerDay)
 *
 * Uses a ReentrantLock and audit log released/recorded in a finally block.
 */
public class ClashValidator {
    private static final ReentrantLock VALIDATION_LOCK = new ReentrantLock();
    private static final List<String> VALIDATION_LOG = new ArrayList<>();

    private ClashValidator() {
    }

    public static List<String> getValidationLog() {
        return new ArrayList<>(VALIDATION_LOG);
    }

    /**
     * Validates placing a specific teacher into targetSection at (dayIdx, periodIdx).
     */
    public static void validateSlotAssignment(DataStore store,
                                              Section targetSection,
                                              WeekParity parity,
                                              int dayIdx,
                                              int periodIdx,
                                              String teacherId,
                                              boolean allowOverwriteTargetSection)
            throws SectionClashException, TeacherClashException, OverloadedTeacherException {

        VALIDATION_LOCK.lock();
        String outcome = "OK";
        try {
            TimetableConfig config = store.getConfig();
            Day day = Day.activeDays(config.getWorkingDays())[dayIdx];
            TimetableSlot[][] grid = targetSection.getGrid(parity);

            if (grid == null || dayIdx < 0 || dayIdx >= grid.length
                    || periodIdx < 0 || periodIdx >= grid[dayIdx].length) {
                outcome = "SectionClashException (out of bounds)";
                throw new SectionClashException(
                        "Invalid timetable coordinates for section " + targetSection.getId(),
                        targetSection.getId(), day, periodIdx);
            }

            TimetableSlot targetSlot = grid[dayIdx][periodIdx];
            if (targetSlot != null && targetSlot.isBreakOrLunch()) {
                outcome = "SectionClashException (break/lunch)";
                throw new SectionClashException(
                        "Cannot schedule into a " + targetSlot.getSlotKind() + " period ("
                                + day.getShortName() + " P" + (periodIdx + 1) + ").",
                        targetSection.getId(), day, periodIdx);
            }

            if (!allowOverwriteTargetSection && targetSlot != null && targetSlot.isOccupiedTeachingSlot()) {
                outcome = "SectionClashException (occupied)";
                throw new SectionClashException(
                        "Section " + targetSection.getId() + " already has "
                                + targetSlot.getSubjectCode() + " at " + day.getShortName()
                                + " P" + (periodIdx + 1) + ".",
                        targetSection.getId(), day, periodIdx);
            }

            if (teacherId != null && !teacherId.isBlank()) {
                Teacher teacher = store.findTeacherById(teacherId);
                if (teacher != null) {
                    if (teacher.isUnavailable(dayIdx, periodIdx)) {
                        outcome = "TeacherClashException (unavailable)";
                        throw new TeacherClashException(
                                "Teacher " + teacher.getName() + " (" + teacher.getId()
                                        + ") is marked unavailable on " + day.getDisplayName()
                                        + " Period " + (periodIdx + 1) + ".",
                                teacher.getId(), targetSection.getId(), day, periodIdx);
                    }

                    // Check all other sections for teacher clash at the same day & period
                    for (Section other : store.getSectionsArray()) {
                        if (other.getId().equalsIgnoreCase(targetSection.getId())) {
                            continue;
                        }
                        TimetableSlot[][] otherGrid = other.getGrid(parity);
                        if (otherGrid != null && dayIdx < otherGrid.length && periodIdx < otherGrid[dayIdx].length) {
                            TimetableSlot otherSlot = otherGrid[dayIdx][periodIdx];
                            if (otherSlot != null && otherSlot.isOccupiedTeachingSlot()
                                    && teacher.getId().equalsIgnoreCase(otherSlot.getTeacherId())) {
                                outcome = "TeacherClashException (busy in " + other.getId() + ")";
                                throw new TeacherClashException(
                                        "Clash: Teacher " + teacher.getName() + " (" + teacher.getId()
                                                + ") is already teaching " + otherSlot.getSubjectCode()
                                                + " in section " + other.getId() + " on "
                                                + day.getDisplayName() + " Period " + (periodIdx + 1) + ".",
                                        teacher.getId(), other.getId(), day, periodIdx);
                            }
                        }
                    }

                    // Check daily load limit
                    int dayLoad = countTeacherPeriodsOnDay(store, parity, teacher.getId(), dayIdx);
                    // Subtract 1 if targetSection already had this teacher at (dayIdx, periodIdx)
                    if (allowOverwriteTargetSection && targetSlot != null && targetSlot.isOccupiedTeachingSlot()
                            && teacher.getId().equalsIgnoreCase(targetSlot.getTeacherId())) {
                        dayLoad--;
                    }
                    if (dayLoad + 1 > teacher.getMaxPeriodsPerDay()) {
                        outcome = "OverloadedTeacherException (" + (dayLoad + 1) + "/" + teacher.getMaxPeriodsPerDay() + ")";
                        throw new OverloadedTeacherException(
                                "Overload: Teacher " + teacher.getName() + " (" + teacher.getId()
                                        + ") would have " + (dayLoad + 1) + " periods on "
                                        + day.getDisplayName() + " (max " + teacher.getMaxPeriodsPerDay() + ").",
                                teacher.getId(), day, dayLoad + 1, teacher.getMaxPeriodsPerDay());
                    }
                }
            }
        } finally {
            VALIDATION_LOG.add("Validate placement " + targetSection.getId() + " D" + dayIdx + "P" + periodIdx + " -> " + outcome);
            if (VALIDATION_LOG.size() > 200) {
                VALIDATION_LOG.remove(0);
            }
            VALIDATION_LOCK.unlock();
        }
    }

    /**
     * Validates swapping two slots (d1, p1) and (d2, p2) inside a section.
     * Explicit try / catch / throw / finally demonstration.
     */
    public static void validateSwap(DataStore store,
                                    Section section,
                                    WeekParity parity,
                                    int d1, int p1,
                                    int d2, int p2)
            throws SectionClashException, TeacherClashException, OverloadedTeacherException {

        VALIDATION_LOCK.lock();
        String auditStatus = "SWAP_VALID";
        try {
            if (d1 == d2 && p1 == p2) {
                auditStatus = "NO_OP_SAME_SLOT";
                throw new SectionClashException("Please select two different slots to swap.",
                        section.getId(), Day.values()[d1], p1);
            }

            TimetableSlot[][] grid = section.getGrid(parity);
            TimetableSlot s1 = grid[d1][p1];
            TimetableSlot s2 = grid[d2][p2];

            Day day1 = Day.values()[d1];
            Day day2 = Day.values()[d2];

            if (s1.isBreakOrLunch() || s2.isBreakOrLunch()) {
                auditStatus = "BREAK_LUNCH_CONFLICT";
                throw new SectionClashException("Cannot swap a BREAK or LUNCH slot.",
                        section.getId(), s1.isBreakOrLunch() ? day1 : day2, s1.isBreakOrLunch() ? p1 : p2);
            }

            if (s1.getLabPart() > 0 || s2.getLabPart() > 0) {
                // Allow swapping only if both are consecutive lab blocks or moving whole pair is not broken,
                // otherwise reject splitting a 2-period consecutive lab block.
                boolean adjacentLabPair = (d1 == d2 && Math.abs(p1 - p2) == 1
                        && s1.getLabPart() > 0 && s2.getLabPart() > 0
                        && s1.getSubjectCode().equals(s2.getSubjectCode()));
                if (!adjacentLabPair) {
                    auditStatus = "LAB_BLOCK_SPLIT_CONFLICT";
                    throw new SectionClashException(
                            "Cannot split a 2-period consecutive lab session ("
                                    + (s1.getLabPart() > 0 ? s1.getSubjectCode() : s2.getSubjectCode())
                                    + "). Regenerate or swap non-lab periods.",
                            section.getId(), s1.getLabPart() > 0 ? day1 : day2, s1.getLabPart() > 0 ? p1 : p2);
                }
            }

            // Simulate s1 moving to (d2, p2) and s2 moving to (d1, p1)
            if (s1.isOccupiedTeachingSlot()) {
                validateSingleTeacherMove(store, section, parity, s1.getTeacherId(), d1, d2, p2, s2);
            }
            if (s2.isOccupiedTeachingSlot()) {
                validateSingleTeacherMove(store, section, parity, s2.getTeacherId(), d2, d1, p1, s1);
            }
        } catch (SectionClashException | TeacherClashException | OverloadedTeacherException ex) {
            auditStatus = "REJECTED: " + ex.getClass().getSimpleName();
            throw ex;
        } finally {
            VALIDATION_LOG.add("Swap validation [" + section.getId() + " (" + d1 + "," + p1 + ")<->(" + d2 + "," + p2 + ")]: " + auditStatus);
            if (VALIDATION_LOG.size() > 200) {
                VALIDATION_LOG.remove(0);
            }
            VALIDATION_LOCK.unlock();
        }
    }

    private static void validateSingleTeacherMove(DataStore store,
                                                  Section section,
                                                  WeekParity parity,
                                                  String teacherId,
                                                  int fromDay,
                                                  int toDay,
                                                  int toPeriod,
                                                  TimetableSlot displacedSlotAtTarget)
            throws TeacherClashException, OverloadedTeacherException {

        if (teacherId == null || teacherId.isBlank()) {
            return;
        }
        Teacher teacher = store.findTeacherById(teacherId);
        if (teacher == null) {
            return;
        }
        Day targetDay = Day.values()[toDay];

        if (teacher.isUnavailable(toDay, toPeriod)) {
            throw new TeacherClashException(
                    "Teacher " + teacher.getName() + " (" + teacher.getId()
                            + ") is unavailable on " + targetDay.getDisplayName()
                            + " Period " + (toPeriod + 1) + ".",
                    teacher.getId(), section.getId(), targetDay, toPeriod);
        }

        // Check all other sections at (toDay, toPeriod)
        for (Section other : store.getSectionsArray()) {
            if (other.getId().equalsIgnoreCase(section.getId())) {
                continue;
            }
            TimetableSlot[][] otherGrid = other.getGrid(parity);
            if (otherGrid != null && toDay < otherGrid.length && toPeriod < otherGrid[toDay].length) {
                TimetableSlot otherSlot = otherGrid[toDay][toPeriod];
                if (otherSlot != null && otherSlot.isOccupiedTeachingSlot()
                        && teacher.getId().equalsIgnoreCase(otherSlot.getTeacherId())) {
                    throw new TeacherClashException(
                            "Teacher Clash: " + teacher.getName() + " (" + teacher.getId()
                                    + ") is already teaching " + otherSlot.getSubjectCode()
                                    + " in " + other.getId() + " at " + targetDay.getShortName()
                                    + " P" + (toPeriod + 1) + ".",
                            teacher.getId(), other.getId(), targetDay, toPeriod);
                }
            }
        }

        // Check daily max periods if moving across different days
        if (fromDay != toDay) {
            boolean sameTeacherWasAtTarget = displacedSlotAtTarget != null
                    && displacedSlotAtTarget.isOccupiedTeachingSlot()
                    && teacher.getId().equalsIgnoreCase(displacedSlotAtTarget.getTeacherId());
            if (!sameTeacherWasAtTarget) {
                int currentTargetDayLoad = countTeacherPeriodsOnDay(store, parity, teacher.getId(), toDay);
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

    public static int countTeacherPeriodsOnDay(DataStore store, WeekParity parity,
                                               String teacherId, int dayIdx) {
        if (teacherId == null || teacherId.isBlank()) {
            return 0;
        }
        int count = 0;
        for (Section sec : store.getSectionsArray()) {
            TimetableSlot[][] grid = sec.getGrid(parity);
            if (grid != null && dayIdx >= 0 && dayIdx < grid.length) {
                for (int p = 0; p < grid[dayIdx].length; p++) {
                    TimetableSlot slot = grid[dayIdx][p];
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

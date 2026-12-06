package com.timetable.model;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Configuration for working days, real-time daily schedule (start time, period length,
 * break/lunch positions and durations), morning slot threshold, and Week A/B alternation.
 * All slot start/end times are computed dynamically from start time + period/break/lunch lengths.
 */
public class TimetableConfig {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private int workingDays = 6;                // Mon-Sat
    private int teachingPeriodsPerDay = 6;      // P1..P6
    private LocalTime dayStartTime = LocalTime.of(9, 30);
    private int periodLengthMinutes = 60;
    private int breakAfterTeachingPeriod = 2; // After P2 (0 = none)
    private int breakDurationMinutes = 20;
    private int lunchAfterTeachingPeriod = 4; // After P4 (0 = none)
    private int lunchDurationMinutes = 40;
    private int morningPeriodCutoff = 3;        // Slot index cutoff for morning preference (0..3 => P1..P3)
    private boolean alternatingWeeksEnabled = false;
    private LocalDate semesterStartDate = LocalDate.of(2026, 1, 5);

    public int getWorkingDays() {
        return workingDays;
    }

    public void setWorkingDays(int workingDays) {
        this.workingDays = Math.max(1, Math.min(6, workingDays));
    }

    public int getTeachingPeriodsPerDay() {
        return teachingPeriodsPerDay;
    }

    public void setTeachingPeriodsPerDay(int teachingPeriodsPerDay) {
        this.teachingPeriodsPerDay = Math.max(3, Math.min(9, teachingPeriodsPerDay));
        if (breakAfterTeachingPeriod > this.teachingPeriodsPerDay) {
            breakAfterTeachingPeriod = 0;
        }
        if (lunchAfterTeachingPeriod > this.teachingPeriodsPerDay) {
            lunchAfterTeachingPeriod = 0;
        }
    }

    /**
     * Total columns per day in the timetable 2D grid (teaching periods + break + lunch).
     */
    public int getPeriodsPerDay() {
        int total = teachingPeriodsPerDay;
        if (hasBreak()) {
            total++;
        }
        if (hasLunch()) {
            total++;
        }
        return total;
    }

    public void setPeriodsPerDay(int totalSlots) {
        int extras = (hasBreak() ? 1 : 0) + (hasLunch() ? 1 : 0);
        setTeachingPeriodsPerDay(Math.max(3, totalSlots - extras));
    }

    public LocalTime getDayStartTime() {
        return dayStartTime;
    }

    public void setDayStartTime(LocalTime dayStartTime) {
        this.dayStartTime = dayStartTime != null ? dayStartTime : LocalTime.of(9, 30);
    }

    public int getPeriodLengthMinutes() {
        return periodLengthMinutes;
    }

    public void setPeriodLengthMinutes(int periodLengthMinutes) {
        this.periodLengthMinutes = Math.max(20, Math.min(180, periodLengthMinutes));
    }

    public int getBreakAfterTeachingPeriod() {
        return breakAfterTeachingPeriod;
    }

    public void setBreakAfterTeachingPeriod(int breakAfterTeachingPeriod) {
        if (breakAfterTeachingPeriod <= 0 || breakAfterTeachingPeriod >= teachingPeriodsPerDay) {
            this.breakAfterTeachingPeriod = 0;
        } else {
            this.breakAfterTeachingPeriod = breakAfterTeachingPeriod;
        }
    }

    public int getBreakDurationMinutes() {
        return breakDurationMinutes;
    }

    public void setBreakDurationMinutes(int breakDurationMinutes) {
        this.breakDurationMinutes = Math.max(5, Math.min(120, breakDurationMinutes));
    }

    public int getLunchAfterTeachingPeriod() {
        return lunchAfterTeachingPeriod;
    }

    public void setLunchAfterTeachingPeriod(int lunchAfterTeachingPeriod) {
        if (lunchAfterTeachingPeriod <= 0 || lunchAfterTeachingPeriod >= teachingPeriodsPerDay) {
            this.lunchAfterTeachingPeriod = 0;
        } else {
            this.lunchAfterTeachingPeriod = lunchAfterTeachingPeriod;
        }
    }

    public int getLunchDurationMinutes() {
        return lunchDurationMinutes;
    }

    public void setLunchDurationMinutes(int lunchDurationMinutes) {
        this.lunchDurationMinutes = Math.max(10, Math.min(120, lunchDurationMinutes));
    }

    public boolean hasBreak() {
        return breakAfterTeachingPeriod > 0 && breakAfterTeachingPeriod < teachingPeriodsPerDay;
    }

    public boolean hasLunch() {
        return lunchAfterTeachingPeriod > 0
                && lunchAfterTeachingPeriod < teachingPeriodsPerDay
                && lunchAfterTeachingPeriod != breakAfterTeachingPeriod;
    }

    /**
     * 0-based slot index of Break in the 2D timetable grid (-1 if disabled).
     */
    public int getBreakPeriodIndex() {
        if (!hasBreak()) {
            return -1;
        }
        int idx = breakAfterTeachingPeriod;
        if (hasLunch() && lunchAfterTeachingPeriod < breakAfterTeachingPeriod) {
            idx++;
        }
        return idx;
    }

    public void setBreakPeriodIndex(int slotIndex) {
        if (slotIndex <= 0) {
            this.breakAfterTeachingPeriod = 0;
        } else {
            int teachingPos = slotIndex;
            if (hasLunch() && getLunchPeriodIndex() < slotIndex) {
                teachingPos--;
            }
            setBreakAfterTeachingPeriod(teachingPos);
        }
    }

    /**
     * 0-based slot index of Lunch in the 2D timetable grid (-1 if disabled).
     */
    public int getLunchPeriodIndex() {
        if (!hasLunch()) {
            return -1;
        }
        int idx = lunchAfterTeachingPeriod;
        if (hasBreak() && breakAfterTeachingPeriod < lunchAfterTeachingPeriod) {
            idx++;
        }
        return idx;
    }

    public void setLunchPeriodIndex(int slotIndex) {
        if (slotIndex <= 0) {
            this.lunchAfterTeachingPeriod = 0;
        } else {
            int teachingPos = slotIndex;
            if (hasBreak() && getBreakPeriodIndex() < slotIndex) {
                teachingPos--;
            }
            setLunchAfterTeachingPeriod(teachingPos);
        }
    }

    public int getMorningPeriodCutoff() {
        return morningPeriodCutoff;
    }

    public void setMorningPeriodCutoff(int morningPeriodCutoff) {
        this.morningPeriodCutoff = Math.max(1, Math.min(Math.max(1, getPeriodsPerDay() - 1), morningPeriodCutoff));
    }

    public boolean isAlternatingWeeksEnabled() {
        return alternatingWeeksEnabled;
    }

    public void setAlternatingWeeksEnabled(boolean alternatingWeeksEnabled) {
        this.alternatingWeeksEnabled = alternatingWeeksEnabled;
    }

    public LocalDate getSemesterStartDate() {
        return semesterStartDate;
    }

    public void setSemesterStartDate(LocalDate semesterStartDate) {
        this.semesterStartDate = semesterStartDate != null ? semesterStartDate : LocalDate.of(2026, 1, 5);
    }

    public boolean isBreakSlot(int slotIndex) {
        return hasBreak() && slotIndex == getBreakPeriodIndex();
    }

    public boolean isLunchSlot(int slotIndex) {
        return hasLunch() && slotIndex == getLunchPeriodIndex();
    }

    public boolean isBreakOrLunch(int slotIndex) {
        return isBreakSlot(slotIndex) || isLunchSlot(slotIndex);
    }

    /**
     * Returns 1-based teaching period number (P1..Pn), or -1 if the slot is BREAK or LUNCH.
     */
    public int getTeachingPeriodNumber(int slotIndex) {
        if (isBreakOrLunch(slotIndex) || slotIndex < 0 || slotIndex >= getPeriodsPerDay()) {
            return -1;
        }
        int count = 0;
        for (int i = 0; i <= slotIndex; i++) {
            if (!isBreakOrLunch(i)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Dynamically computes the start time of the given 0-based grid slot.
     */
    public LocalTime getSlotStartTime(int slotIndex) {
        LocalTime cursor = dayStartTime;
        for (int i = 0; i < slotIndex; i++) {
            cursor = cursor.plusMinutes(getSlotDurationMinutes(i));
        }
        return cursor;
    }

    /**
     * Dynamically computes the end time of the given 0-based grid slot.
     */
    public LocalTime getSlotEndTime(int slotIndex) {
        return getSlotStartTime(slotIndex).plusMinutes(getSlotDurationMinutes(slotIndex));
    }

    public int getSlotDurationMinutes(int slotIndex) {
        if (isBreakSlot(slotIndex)) {
            return breakDurationMinutes;
        }
        if (isLunchSlot(slotIndex)) {
            return lunchDurationMinutes;
        }
        return periodLengthMinutes;
    }

    public String getSlotTimeRange(int slotIndex) {
        return getSlotStartTime(slotIndex).format(TIME_FMT) + "-" + getSlotEndTime(slotIndex).format(TIME_FMT);
    }

    public String getSlotShortName(int slotIndex) {
        if (isBreakSlot(slotIndex)) {
            return "BREAK";
        }
        if (isLunchSlot(slotIndex)) {
            return "LUNCH";
        }
        int pNum = getTeachingPeriodNumber(slotIndex);
        return pNum > 0 ? ("P" + pNum) : ("Slot " + (slotIndex + 1));
    }

    /**
     * Returns full column header including computed time range, e.g. "P1 09:30-10:30" or "BREAK 11:30-11:50".
     */
    public String getPeriodHeader(int slotIndex) {
        return getSlotShortName(slotIndex) + " " + getSlotTimeRange(slotIndex);
    }
}

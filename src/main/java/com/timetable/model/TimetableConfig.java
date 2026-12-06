package com.timetable.model;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Configuration for working days and dynamic real-time daily schedule.
 * All start/end times are computed from dayStartTime, periodLengthMinutes,
 * teachingPeriodsPerDay, and break/lunch positions and lengths.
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
    private int morningPeriodCutoff = 3;        // Grid slot index cutoff for KEY subject preference (P1..P3)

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
        if (breakAfterTeachingPeriod >= this.teachingPeriodsPerDay) {
            breakAfterTeachingPeriod = 0;
        }
        if (lunchAfterTeachingPeriod >= this.teachingPeriodsPerDay) {
            lunchAfterTeachingPeriod = 0;
        }
    }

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

    public int getMorningPeriodCutoff() {
        return morningPeriodCutoff;
    }

    public void setMorningPeriodCutoff(int morningPeriodCutoff) {
        this.morningPeriodCutoff = Math.max(1, Math.min(Math.max(1, getPeriodsPerDay() - 1), morningPeriodCutoff));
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

    public LocalTime getSlotStartTime(int slotIndex) {
        LocalTime cursor = dayStartTime;
        for (int i = 0; i < slotIndex; i++) {
            cursor = cursor.plusMinutes(getSlotDurationMinutes(i));
        }
        return cursor;
    }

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

    public String getPeriodHeader(int slotIndex) {
        return getSlotShortName(slotIndex) + " " + getSlotTimeRange(slotIndex);
    }
}

package com.timetable.model;

import java.time.LocalDate;

/**
 * Configuration for working days, periods per day, break/lunch slots,
 * morning slot threshold, and Week A/B alternation.
 */
public class TimetableConfig {
    private int workingDays = 6;        // Mon-Sat
    private int periodsPerDay = 8;      // 8 slots per day (including break & lunch)
    private int morningPeriodCutoff = 3; // 0-based indices 0..3 considered morning slots
    private int breakPeriodIndex = 2;   // 3rd slot (0-based 2) = Break
    private int lunchPeriodIndex = 5;   // 6th slot (0-based 5) = Lunch
    private boolean alternatingWeeksEnabled = false;
    private LocalDate semesterStartDate = LocalDate.of(2026, 1, 5); // Monday

    public int getWorkingDays() {
        return workingDays;
    }

    public void setWorkingDays(int workingDays) {
        this.workingDays = Math.max(1, Math.min(6, workingDays));
    }

    public int getPeriodsPerDay() {
        return periodsPerDay;
    }

    public void setPeriodsPerDay(int periodsPerDay) {
        this.periodsPerDay = Math.max(4, Math.min(10, periodsPerDay));
    }

    public int getMorningPeriodCutoff() {
        return morningPeriodCutoff;
    }

    public void setMorningPeriodCutoff(int morningPeriodCutoff) {
        this.morningPeriodCutoff = Math.max(1, Math.min(periodsPerDay - 1, morningPeriodCutoff));
    }

    public int getBreakPeriodIndex() {
        return breakPeriodIndex;
    }

    public void setBreakPeriodIndex(int breakPeriodIndex) {
        this.breakPeriodIndex = breakPeriodIndex;
    }

    public int getLunchPeriodIndex() {
        return lunchPeriodIndex;
    }

    public void setLunchPeriodIndex(int lunchPeriodIndex) {
        this.lunchPeriodIndex = lunchPeriodIndex;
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

    public boolean isBreakOrLunch(int periodIndex) {
        return periodIndex == breakPeriodIndex || periodIndex == lunchPeriodIndex;
    }

    public String getPeriodHeader(int periodIndex) {
        if (periodIndex == breakPeriodIndex) {
            return "P" + (periodIndex + 1) + " (BREAK)";
        }
        if (periodIndex == lunchPeriodIndex) {
            return "P" + (periodIndex + 1) + " (LUNCH)";
        }
        return "Period " + (periodIndex + 1);
    }
}

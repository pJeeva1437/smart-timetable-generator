package com.timetable.model;

/**
 * OOP CONCEPT: Inheritance + Polymorphism (ElectiveSubject extends Subject)
 * Elective subjects occupy single periods and have lower priority than core/lab subjects,
 * making them flexible to place across remaining or alternating Week A/B slots.
 */
public class ElectiveSubject extends Subject {

    public ElectiveSubject(String code, String name, Department department,
                           int baseWeeklyPeriods, boolean keySubject, WeekParity weekParity) {
        super(code, name, SubjectType.ELECTIVE, department, baseWeeklyPeriods, keySubject, weekParity);
    }

    @Override
    public int getPeriodsPerWeek() {
        return isKeySubject() ? getBaseWeeklyPeriods() + 1 : getBaseWeeklyPeriods();
    }

    @Override
    public int getBlockSize() {
        return 1;
    }

    @Override
    public int getPriority() {
        return isKeySubject() ? 70 : 40;
    }
}

package com.timetable.model;

/**
 * OOP CONCEPT: Abstract Class + Inheritance + Interface (Adjustable, Schedulable)
 * Base class for all subjects. NormalSubject, KeySubject, and LabSubject override
 * getPeriodsPerWeek(), getBlockSize(), and getPriority() polymorphically.
 */
public abstract class Subject implements Adjustable, Schedulable {
    private String code;
    private String name;
    private SubjectType type;
    private int baseWeeklyPeriods;

    protected Subject(String code, String name, SubjectType type, int baseWeeklyPeriods) {
        this.code = code != null ? code.trim().toUpperCase() : "";
        this.name = name != null ? name.trim() : "";
        this.type = type != null ? type : SubjectType.NORMAL;
        this.baseWeeklyPeriods = Math.max(1, baseWeeklyPeriods);
    }

    /**
     * Polymorphic factory using SubjectType enum and base weekly periods.
     */
    public static Subject create(String code, String name, SubjectType type, int baseWeeklyPeriods) {
        SubjectType resolved = type != null ? type : SubjectType.NORMAL;
        return switch (resolved) {
            case NORMAL -> new NormalSubject(code, name, baseWeeklyPeriods);
            case KEY -> new KeySubject(code, name, baseWeeklyPeriods);
            case LAB -> new LabSubject(code, name, baseWeeklyPeriods);
        };
    }

    /**
     * Convenience factory when the caller specifies the desired effective periods/week (e.g., 6 for KEY).
     */
    public static Subject createWithEffectivePeriods(String code, String name, SubjectType type, int effectivePeriods) {
        SubjectType resolved = type != null ? type : SubjectType.NORMAL;
        int base = (resolved == SubjectType.KEY)
                ? Math.max(1, effectivePeriods - KeySubject.KEY_EXTRA_PERIODS)
                : Math.max(1, effectivePeriods);
        return create(code, name, resolved, base);
    }

    public abstract int getPeriodsPerWeek();

    public abstract int getBlockSize();

    public abstract int getPriority();

    public boolean isKeySubject() {
        return type == SubjectType.KEY;
    }

    // OOP CONCEPT: Interface Adjustable implementation
    @Override
    public void increasePeriods(int amount) {
        if (amount > 0) {
            this.baseWeeklyPeriods += amount;
        }
    }

    @Override
    public void decreasePeriods(int amount) {
        if (amount > 0) {
            this.baseWeeklyPeriods = Math.max(1, this.baseWeeklyPeriods - amount);
        }
    }

    // OOP CONCEPT: Interface Schedulable implementation
    @Override
    public String getScheduleId() {
        return code;
    }

    @Override
    public String getDisplayLabel() {
        return code + " - " + name;
    }

    @Override
    public int getRequiredPeriods() {
        return getPeriodsPerWeek();
    }

    @Override
    public boolean isSchedulable() {
        return getPeriodsPerWeek() > 0 && !code.isBlank();
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code != null ? code.trim().toUpperCase() : "";
    }

    public String getSubjectId() {
        return code;
    }

    public void setSubjectId(String subjectId) {
        setCode(subjectId);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name != null ? name.trim() : "";
    }

    public SubjectType getType() {
        return type;
    }

    public void setType(SubjectType type) {
        this.type = type != null ? type : SubjectType.NORMAL;
    }

    public int getBaseWeeklyPeriods() {
        return baseWeeklyPeriods;
    }

    public void setBaseWeeklyPeriods(int baseWeeklyPeriods) {
        this.baseWeeklyPeriods = Math.max(1, baseWeeklyPeriods);
    }

    @Override
    public String toString() {
        return name + " (" + code + ")";
    }
}

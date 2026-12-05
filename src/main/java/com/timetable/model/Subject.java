package com.timetable.model;

/**
 * OOP CONCEPT: Abstract Class + Inheritance + Interfaces (Adjustable, Schedulable)
 * Base class for all subjects in the curriculum.
 * Subclasses (CoreSubject, LabSubject, ElectiveSubject) override getPeriodsPerWeek(),
 * getBlockSize(), and getPriority() to provide polymorphic scheduling behavior.
 */
public abstract class Subject implements Adjustable, Schedulable {
    private String code;
    private String name;
    private SubjectType type;
    private Department department;
    private int baseWeeklyPeriods;
    private boolean keySubject;
    private WeekParity weekParity;

    protected Subject(String code, String name, SubjectType type, Department department,
                      int baseWeeklyPeriods, boolean keySubject, WeekParity weekParity) {
        this.code = code != null ? code.trim().toUpperCase() : "";
        this.name = name != null ? name.trim() : "";
        this.type = type != null ? type : SubjectType.CORE;
        this.department = department != null ? department : Department.COMPUTER_SCIENCE;
        this.baseWeeklyPeriods = Math.max(1, baseWeeklyPeriods);
        this.keySubject = keySubject;
        this.weekParity = weekParity != null ? weekParity : WeekParity.EVERY_WEEK;
    }

    /**
     * Polymorphic factory using SubjectType enum to instantiate the appropriate subclass.
     */
    public static Subject create(String code, String name, SubjectType type, Department department,
                                 int baseWeeklyPeriods, boolean keySubject, WeekParity weekParity) {
        SubjectType resolved = type != null ? type : SubjectType.CORE;
        return switch (resolved) {
            case CORE -> new CoreSubject(code, name, department, baseWeeklyPeriods, keySubject, weekParity);
            case LAB -> new LabSubject(code, name, department, baseWeeklyPeriods, keySubject, weekParity);
            case ELECTIVE -> new ElectiveSubject(code, name, department, baseWeeklyPeriods, keySubject, weekParity);
        };
    }

    // Polymorphic abstract methods overridden by CoreSubject, LabSubject, ElectiveSubject
    public abstract int getPeriodsPerWeek();

    public abstract int getBlockSize();

    public abstract int getPriority();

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

    // Getters and setters
    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code != null ? code.trim().toUpperCase() : "";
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
        this.type = type != null ? type : SubjectType.CORE;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department != null ? department : Department.COMPUTER_SCIENCE;
    }

    public int getBaseWeeklyPeriods() {
        return baseWeeklyPeriods;
    }

    public void setBaseWeeklyPeriods(int baseWeeklyPeriods) {
        this.baseWeeklyPeriods = Math.max(1, baseWeeklyPeriods);
    }

    public boolean isKeySubject() {
        return keySubject;
    }

    public void setKeySubject(boolean keySubject) {
        this.keySubject = keySubject;
    }

    public WeekParity getWeekParity() {
        return weekParity;
    }

    public void setWeekParity(WeekParity weekParity) {
        this.weekParity = weekParity != null ? weekParity : WeekParity.EVERY_WEEK;
    }

    @Override
    public String toString() {
        return code + " (" + name + ")";
    }
}

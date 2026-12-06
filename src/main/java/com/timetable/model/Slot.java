package com.timetable.model;

/**
 * OOP CONCEPT: Class (Slot) implementing Schedulable with getters/setters.
 * Represents one cell in a 2D Slot[][] timetable grid (days x periods).
 */
public class Slot implements Schedulable {
    public enum SlotKind {
        REGULAR,
        FREE,
        BREAK,
        LUNCH
    }

    private Day day;
    private int periodIndex;
    private String classId;
    private String subjectCode;
    private String subjectName;
    private SubjectType subjectType;
    private String teacherId;
    private String teacherName;
    private SlotKind slotKind;
    private int labPart; // 0 = regular, 1 = Lab 1/2, 2 = Lab 2/2

    public Slot(Day day, int periodIndex, String classId, SlotKind slotKind) {
        this.day = day;
        this.periodIndex = periodIndex;
        this.classId = classId != null ? classId : "";
        this.slotKind = slotKind != null ? slotKind : SlotKind.FREE;
        this.subjectCode = "";
        this.subjectName = "";
        this.teacherId = "";
        this.teacherName = "";
    }

    public static Slot freeSlot(Day day, int periodIndex, String classId) {
        return new Slot(day, periodIndex, classId, SlotKind.FREE);
    }

    public static Slot breakSlot(Day day, int periodIndex, String classId, boolean isLunch) {
        Slot slot = new Slot(day, periodIndex, classId, isLunch ? SlotKind.LUNCH : SlotKind.BREAK);
        slot.setSubjectName(isLunch ? "LUNCH" : "BREAK");
        return slot;
    }

    public Slot copy() {
        Slot clone = new Slot(day, periodIndex, classId, slotKind);
        clone.subjectCode = subjectCode;
        clone.subjectName = subjectName;
        clone.subjectType = subjectType;
        clone.teacherId = teacherId;
        clone.teacherName = teacherName;
        clone.labPart = labPart;
        return clone;
    }

    public boolean isOccupiedTeachingSlot() {
        return slotKind == SlotKind.REGULAR && subjectCode != null && !subjectCode.isBlank();
    }

    public boolean isBreakOrLunch() {
        return slotKind == SlotKind.BREAK || slotKind == SlotKind.LUNCH;
    }

    public boolean isKeySubject() {
        return subjectType == SubjectType.KEY;
    }

    @Override
    public String getScheduleId() {
        return classId + ":" + (day != null ? day.name() : "") + ":" + periodIndex;
    }

    @Override
    public String getDisplayLabel() {
        if (slotKind == SlotKind.BREAK) {
            return "BREAK";
        }
        if (slotKind == SlotKind.LUNCH) {
            return "LUNCH";
        }
        if (slotKind == SlotKind.FREE || subjectCode == null || subjectCode.isBlank()) {
            return "FREE";
        }
        String labSuffix = labPart > 0 ? " [Lab " + labPart + "/2]" : "";
        String subjLabel = (subjectName != null && !subjectName.isBlank())
                ? subjectName + " (" + subjectCode + ")"
                : subjectCode;
        String teacherLabel = (teacherName != null && !teacherName.isBlank()) ? teacherName : teacherId;
        return subjLabel + labSuffix + " (" + teacherLabel + ")";
    }

    @Override
    public int getRequiredPeriods() {
        return isOccupiedTeachingSlot() ? 1 : 0;
    }

    @Override
    public boolean isSchedulable() {
        return slotKind == SlotKind.FREE;
    }

    public Day getDay() {
        return day;
    }

    public void setDay(Day day) {
        this.day = day;
    }

    public int getPeriodIndex() {
        return periodIndex;
    }

    public void setPeriodIndex(int periodIndex) {
        this.periodIndex = periodIndex;
    }

    public String getClassId() {
        return classId;
    }

    public void setClassId(String classId) {
        this.classId = classId != null ? classId : "";
    }

    public String getSubjectCode() {
        return subjectCode;
    }

    public void setSubjectCode(String subjectCode) {
        this.subjectCode = subjectCode != null ? subjectCode : "";
    }

    public String getSubjectName() {
        return subjectName;
    }

    public void setSubjectName(String subjectName) {
        this.subjectName = subjectName != null ? subjectName : "";
    }

    public SubjectType getSubjectType() {
        return subjectType;
    }

    public void setSubjectType(SubjectType subjectType) {
        this.subjectType = subjectType;
    }

    public String getTeacherId() {
        return teacherId;
    }

    public void setTeacherId(String teacherId) {
        this.teacherId = teacherId != null ? teacherId : "";
    }

    public String getTeacherName() {
        return teacherName;
    }

    public void setTeacherName(String teacherName) {
        this.teacherName = teacherName != null ? teacherName : "";
    }

    public SlotKind getSlotKind() {
        return slotKind;
    }

    public void setSlotKind(SlotKind slotKind) {
        this.slotKind = slotKind != null ? slotKind : SlotKind.FREE;
    }

    public int getLabPart() {
        return labPart;
    }

    public void setLabPart(int labPart) {
        this.labPart = labPart;
    }

    @Override
    public String toString() {
        return getDisplayLabel();
    }
}

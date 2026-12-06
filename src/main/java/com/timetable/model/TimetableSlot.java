package com.timetable.model;

/**
 * OOP CONCEPT: Class implementing Schedulable interface with getters/setters.
 * Represents a single cell in a 2D TimetableSlot[][] grid (day x period).
 */
public class TimetableSlot implements Schedulable {
    public enum SlotKind {
        REGULAR,
        FREE,
        BREAK,
        LUNCH,
        HOLIDAY
    }

    private Day day;
    private int periodIndex;
    private String sectionId;
    private String subjectCode;
    private String subjectName;
    private SubjectType subjectType;
    private String teacherId;
    private String teacherName;
    private SlotKind slotKind;
    private boolean keySubject;
    private int labPart; // 0 = regular, 1 = Lab Pt 1, 2 = Lab Pt 2
    private WeekParity weekParity;
    private boolean substituted;
    private String originalTeacherId;
    private String originalTeacherName;
    private String holidayReason;

    public TimetableSlot(Day day, int periodIndex, String sectionId, SlotKind slotKind) {
        this.day = day;
        this.periodIndex = periodIndex;
        this.sectionId = sectionId != null ? sectionId : "";
        this.slotKind = slotKind != null ? slotKind : SlotKind.FREE;
        this.weekParity = WeekParity.EVERY_WEEK;
        this.subjectCode = "";
        this.subjectName = "";
        this.teacherId = "";
        this.teacherName = "";
        this.originalTeacherId = "";
        this.originalTeacherName = "";
        this.holidayReason = "";
    }

    public static TimetableSlot freeSlot(Day day, int periodIndex, String sectionId) {
        return new TimetableSlot(day, periodIndex, sectionId, SlotKind.FREE);
    }

    public static TimetableSlot breakSlot(Day day, int periodIndex, String sectionId, boolean isLunch) {
        TimetableSlot slot = new TimetableSlot(day, periodIndex, sectionId,
                isLunch ? SlotKind.LUNCH : SlotKind.BREAK);
        slot.setSubjectName(isLunch ? "LUNCH" : "BREAK");
        return slot;
    }

    public TimetableSlot copy() {
        TimetableSlot clone = new TimetableSlot(day, periodIndex, sectionId, slotKind);
        clone.subjectCode = subjectCode;
        clone.subjectName = subjectName;
        clone.subjectType = subjectType;
        clone.teacherId = teacherId;
        clone.teacherName = teacherName;
        clone.keySubject = keySubject;
        clone.labPart = labPart;
        clone.weekParity = weekParity;
        clone.substituted = substituted;
        clone.originalTeacherId = originalTeacherId;
        clone.originalTeacherName = originalTeacherName;
        clone.holidayReason = holidayReason;
        return clone;
    }

    public boolean isOccupiedTeachingSlot() {
        return slotKind == SlotKind.REGULAR && subjectCode != null && !subjectCode.isBlank();
    }

    public boolean isBreakOrLunch() {
        return slotKind == SlotKind.BREAK || slotKind == SlotKind.LUNCH;
    }

    @Override
    public String getScheduleId() {
        return sectionId + ":" + (day != null ? day.name() : "") + ":" + periodIndex;
    }

    @Override
    public String getDisplayLabel() {
        if (slotKind == SlotKind.BREAK) {
            return "BREAK";
        }
        if (slotKind == SlotKind.LUNCH) {
            return "LUNCH";
        }
        if (slotKind == SlotKind.HOLIDAY) {
            return holidayReason != null && !holidayReason.isBlank()
                    ? "HOLIDAY (" + holidayReason + ")"
                    : "HOLIDAY";
        }
        if (slotKind == SlotKind.FREE || subjectCode == null || subjectCode.isBlank()) {
            return "FREE";
        }
        String labSuffix = labPart > 0 ? " [Lab " + labPart + "/2]" : "";
        String subPrefix = substituted ? "[SUB] " : "";
        String subjLabel = (subjectName != null && !subjectName.isBlank()) ? subjectName : subjectCode;
        String teacherLabel = (teacherName != null && !teacherName.isBlank()) ? teacherName : teacherId;
        return subPrefix + subjLabel + labSuffix + " (" + teacherLabel + ")";
    }

    @Override
    public int getRequiredPeriods() {
        return isOccupiedTeachingSlot() ? 1 : 0;
    }

    @Override
    public boolean isSchedulable() {
        return slotKind == SlotKind.FREE;
    }

    // Getters and setters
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

    public String getSectionId() {
        return sectionId;
    }

    public void setSectionId(String sectionId) {
        this.sectionId = sectionId;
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

    public boolean isKeySubject() {
        return keySubject;
    }

    public void setKeySubject(boolean keySubject) {
        this.keySubject = keySubject;
    }

    public int getLabPart() {
        return labPart;
    }

    public void setLabPart(int labPart) {
        this.labPart = labPart;
    }

    public WeekParity getWeekParity() {
        return weekParity;
    }

    public void setWeekParity(WeekParity weekParity) {
        this.weekParity = weekParity != null ? weekParity : WeekParity.EVERY_WEEK;
    }

    public boolean isSubstituted() {
        return substituted;
    }

    public void setSubstituted(boolean substituted) {
        this.substituted = substituted;
    }

    public String getOriginalTeacherId() {
        return originalTeacherId;
    }

    public void setOriginalTeacherId(String originalTeacherId) {
        this.originalTeacherId = originalTeacherId != null ? originalTeacherId : "";
    }

    public String getOriginalTeacherName() {
        return originalTeacherName;
    }

    public void setOriginalTeacherName(String originalTeacherName) {
        this.originalTeacherName = originalTeacherName != null ? originalTeacherName : "";
    }

    public String getHolidayReason() {
        return holidayReason;
    }

    public void setHolidayReason(String holidayReason) {
        this.holidayReason = holidayReason != null ? holidayReason : "";
    }

    @Override
    public String toString() {
        return getDisplayLabel();
    }
}

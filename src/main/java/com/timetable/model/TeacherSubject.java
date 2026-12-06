package com.timetable.model;

import java.util.Objects;

/**
 * OOP CONCEPT: Model class with Subject ID and Subject Name fields + getters/setters.
 * Represents a subject entry associated with a Teacher (stored in ArrayList and array).
 */
public class TeacherSubject {
    private String subjectId;
    private String subjectName;

    public TeacherSubject(String subjectId, String subjectName) {
        this.subjectId = subjectId != null ? subjectId.trim().toUpperCase() : "";
        this.subjectName = subjectName != null ? subjectName.trim() : "";
    }

    public String getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(String subjectId) {
        this.subjectId = subjectId != null ? subjectId.trim().toUpperCase() : "";
    }

    public String getSubjectName() {
        return subjectName;
    }

    public void setSubjectName(String subjectName) {
        this.subjectName = subjectName != null ? subjectName.trim() : "";
    }

    public String getDisplayLabel() {
        return subjectName + " (" + subjectId + ")";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TeacherSubject other)) {
            return false;
        }
        return subjectId.equalsIgnoreCase(other.subjectId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(subjectId.toUpperCase());
    }

    @Override
    public String toString() {
        return getDisplayLabel();
    }
}

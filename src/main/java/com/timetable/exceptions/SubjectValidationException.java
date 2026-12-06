package com.timetable.exceptions;

/**
 * OOP CONCEPT: Custom Checked Exception (SubjectValidationException)
 * Thrown when adding or removing a teacher's subject violates validation rules:
 * - Blank Subject ID or Subject Name
 * - Subject ID already mapped to a different Subject Name across the app
 * - Duplicate subject on the same teacher
 * - Removing a subject currently assigned to a class
 */
public class SubjectValidationException extends Exception {
    public SubjectValidationException(String message) {
        super(message);
    }
}

package com.timetable.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * OOP CONCEPT: Dual collection storage (ArrayList AND arrays of objects Teacher[], Subject[], Section[]).
 * Central in-memory repository shared across scheduler, persistence, reports, and UI.
 */
public class DataStore {
    private final ArrayList<Teacher> teachers = new ArrayList<>();
    private Teacher[] teachersArray = new Teacher[0];

    private final ArrayList<Subject> subjects = new ArrayList<>();
    private Subject[] subjectsArray = new Subject[0];

    private final ArrayList<Section> sections = new ArrayList<>();
    private Section[] sectionsArray = new Section[0];

    private TimetableConfig config = new TimetableConfig();
    private final ArrayList<Holiday> holidays = new ArrayList<>();
    private final ArrayList<SubstitutionOverride> substitutionOverrides = new ArrayList<>();

    public void syncArrays() {
        teachersArray = teachers.toArray(new Teacher[0]);
        subjectsArray = subjects.toArray(new Subject[0]);
        sectionsArray = sections.toArray(new Section[0]);
    }

    // Teacher operations
    public ArrayList<Teacher> getTeachers() {
        return teachers;
    }

    public Teacher[] getTeachersArray() {
        return Arrays.copyOf(teachersArray, teachersArray.length);
    }

    public void setTeachers(List<Teacher> list) {
        teachers.clear();
        if (list != null) {
            teachers.addAll(list);
        }
        syncArrays();
    }

    public void addOrUpdateTeacher(Teacher teacher) {
        for (int i = 0; i < teachers.size(); i++) {
            if (teachers.get(i).getId().equalsIgnoreCase(teacher.getId())) {
                teachers.set(i, teacher);
                syncArrays();
                return;
            }
        }
        teachers.add(teacher);
        syncArrays();
    }

    public void removeTeacher(String teacherId) {
        teachers.removeIf(t -> t.getId().equalsIgnoreCase(teacherId));
        syncArrays();
    }

    public Teacher findTeacherById(String id) {
        if (id == null) {
            return null;
        }
        for (Teacher t : teachersArray) {
            if (t.getId().equalsIgnoreCase(id.trim())) {
                return t;
            }
        }
        return null;
    }

    // Subject operations
    public ArrayList<Subject> getSubjects() {
        return subjects;
    }

    public Subject[] getSubjectsArray() {
        return Arrays.copyOf(subjectsArray, subjectsArray.length);
    }

    public void setSubjects(List<Subject> list) {
        subjects.clear();
        if (list != null) {
            subjects.addAll(list);
        }
        syncArrays();
    }

    public void addOrUpdateSubject(Subject subject) {
        for (int i = 0; i < subjects.size(); i++) {
            if (subjects.get(i).getCode().equalsIgnoreCase(subject.getCode())) {
                subjects.set(i, subject);
                syncArrays();
                return;
            }
        }
        subjects.add(subject);
        syncArrays();
    }

    public void removeSubject(String code) {
        subjects.removeIf(s -> s.getCode().equalsIgnoreCase(code));
        syncArrays();
    }

    public Subject findSubjectByCode(String code) {
        if (code == null) {
            return null;
        }
        for (Subject s : subjectsArray) {
            if (s.getCode().equalsIgnoreCase(code.trim())) {
                return s;
            }
        }
        return null;
    }

    // Section operations
    public ArrayList<Section> getSections() {
        return sections;
    }

    public Section[] getSectionsArray() {
        return Arrays.copyOf(sectionsArray, sectionsArray.length);
    }

    public void setSections(List<Section> list) {
        sections.clear();
        if (list != null) {
            sections.addAll(list);
        }
        syncArrays();
    }

    public void addOrUpdateSection(Section section) {
        for (int i = 0; i < sections.size(); i++) {
            if (sections.get(i).getId().equalsIgnoreCase(section.getId())) {
                sections.set(i, section);
                syncArrays();
                return;
            }
        }
        sections.add(section);
        syncArrays();
    }

    public void removeSection(String sectionId) {
        sections.removeIf(sec -> sec.getId().equalsIgnoreCase(sectionId));
        syncArrays();
    }

    public Section findSectionById(String id) {
        if (id == null) {
            return null;
        }
        for (Section s : sectionsArray) {
            if (s.getId().equalsIgnoreCase(id.trim())) {
                return s;
            }
        }
        return null;
    }

    public TimetableConfig getConfig() {
        return config;
    }

    public void setConfig(TimetableConfig config) {
        this.config = config != null ? config : new TimetableConfig();
    }

    public ArrayList<Holiday> getHolidays() {
        return holidays;
    }

    public ArrayList<SubstitutionOverride> getSubstitutionOverrides() {
        return substitutionOverrides;
    }
}

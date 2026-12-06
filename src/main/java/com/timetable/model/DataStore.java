package com.timetable.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * OOP CONCEPT: Dual collection storage (ArrayList AND arrays of objects Teacher[], Subject[], ClassSection[]).
 */
public class DataStore {
    private final ArrayList<Teacher> teachers = new ArrayList<>();
    private Teacher[] teachersArray = new Teacher[0];

    private final ArrayList<Subject> subjects = new ArrayList<>();
    private Subject[] subjectsArray = new Subject[0];

    private final ArrayList<ClassSection> classes = new ArrayList<>();
    private ClassSection[] classesArray = new ClassSection[0];

    private TimetableConfig config = new TimetableConfig();

    public void syncArrays() {
        teachersArray = teachers.toArray(new Teacher[0]);
        subjectsArray = subjects.toArray(new Subject[0]);
        classesArray = classes.toArray(new ClassSection[0]);
    }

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
        for (ClassSection cls : classes) {
            for (String code : cls.getSubjectCodeArray()) {
                if (teacherId.equalsIgnoreCase(cls.getSubjectTeacherMap().get(code))) {
                    cls.assignSubject(code, "");
                }
            }
        }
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

    public Subject findSubjectByName(String name) {
        if (name == null) {
            return null;
        }
        for (Subject s : subjectsArray) {
            if (s.getName().equalsIgnoreCase(name.trim())) {
                return s;
            }
        }
        return null;
    }

    public ArrayList<ClassSection> getClasses() {
        return classes;
    }

    public ClassSection[] getClassesArray() {
        return Arrays.copyOf(classesArray, classesArray.length);
    }

    public void setClasses(List<ClassSection> list) {
        classes.clear();
        if (list != null) {
            classes.addAll(list);
        }
        syncArrays();
    }

    public void addOrUpdateClass(ClassSection cls) {
        for (int i = 0; i < classes.size(); i++) {
            if (classes.get(i).getId().equalsIgnoreCase(cls.getId())) {
                classes.set(i, cls);
                syncArrays();
                return;
            }
        }
        classes.add(cls);
        syncArrays();
    }

    public void removeClass(String classId) {
        classes.removeIf(c -> c.getId().equalsIgnoreCase(classId));
        syncArrays();
    }

    public ClassSection findClassById(String id) {
        if (id == null) {
            return null;
        }
        for (ClassSection c : classesArray) {
            if (c.getId().equalsIgnoreCase(id.trim())) {
                return c;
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
}

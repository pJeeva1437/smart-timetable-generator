package com.timetable.scheduler;

import com.timetable.exceptions.ClassClashException;
import com.timetable.exceptions.OverloadedTeacherException;
import com.timetable.exceptions.TeacherClashException;
import com.timetable.exceptions.TeacherUnavailableException;
import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Slot;
import com.timetable.model.TimetableChange;

import java.util.Stack;

/**
 * OOP CONCEPT: Stack (java.util.Stack<TimetableChange>) for manual edit UNDO.
 */
public class TimetableEditor {
    private final Stack<TimetableChange> undoStack = new Stack<>();

    public void swapSlots(DataStore store, ClassSection cls, int d1, int p1, int d2, int p2)
            throws ClassClashException, TeacherUnavailableException, TeacherClashException, OverloadedTeacherException {

        ClashValidator.validateSwap(store, cls, d1, p1, d2, p2);

        Slot[][] grid = cls.getTimetableGrid();
        Slot before1 = grid[d1][p1].copy();
        Slot before2 = grid[d2][p2].copy();

        Day day1 = Day.values()[d1];
        Day day2 = Day.values()[d2];
        String desc = cls.getStandardLabel() + ": swapped "
                + day1.getShortName() + " " + store.getConfig().getSlotShortName(p1)
                + " <-> " + day2.getShortName() + " " + store.getConfig().getSlotShortName(p2);

        undoStack.push(new TimetableChange(cls.getId(), d1, p1, before1, d2, p2, before2, desc));

        Slot newAt1 = before2.copy();
        newAt1.setDay(day1);
        newAt1.setPeriodIndex(p1);

        Slot newAt2 = before1.copy();
        newAt2.setDay(day2);
        newAt2.setPeriodIndex(p2);

        grid[d1][p1] = newAt1;
        grid[d2][p2] = newAt2;
    }

    public TimetableChange undoLastEdit(DataStore store) {
        if (undoStack.isEmpty()) {
            return null;
        }
        TimetableChange change = undoStack.pop();
        ClassSection cls = store.findClassById(change.getClassId());
        if (cls != null) {
            Slot[][] grid = cls.getTimetableGrid();
            if (grid != null) {
                grid[change.getDay1()][change.getPeriod1()] = change.getPreviousSlot1().copy();
                grid[change.getDay2()][change.getPeriod2()] = change.getPreviousSlot2().copy();
            }
        }
        return change;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public int getUndoCount() {
        return undoStack.size();
    }

    public void clearHistory() {
        undoStack.clear();
    }
}

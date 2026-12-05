package com.timetable.scheduler;

import com.timetable.exceptions.OverloadedTeacherException;
import com.timetable.exceptions.SectionClashException;
import com.timetable.exceptions.TeacherClashException;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Section;
import com.timetable.model.TimetableChange;
import com.timetable.model.TimetableSlot;
import com.timetable.model.WeekParity;

import java.util.Stack;

/**
 * OOP CONCEPT: Stack (java.util.Stack<TimetableChange>) for manual edit UNDO.
 * Handles validated slot swapping (push on edit) and undo restoration (pop on undo).
 */
public class TimetableEditor {
    private final Stack<TimetableChange> undoStack = new Stack<>();

    public void swapSlots(DataStore store, Section section, WeekParity parity,
                          int d1, int p1, int d2, int p2)
            throws SectionClashException, TeacherClashException, OverloadedTeacherException {

        // Validate first — throws custom checked exception on any clash/overload
        ClashValidator.validateSwap(store, section, parity, d1, p1, d2, p2);

        TimetableSlot[][] grid = section.getGrid(parity);
        TimetableSlot before1 = grid[d1][p1].copy();
        TimetableSlot before2 = grid[d2][p2].copy();

        Day day1 = Day.values()[d1];
        Day day2 = Day.values()[d2];
        String desc = section.getId() + " (" + parity.getDisplayName() + "): swapped "
                + day1.getShortName() + " P" + (p1 + 1)
                + " <-> " + day2.getShortName() + " P" + (p2 + 1);

        // Push snapshot onto Stack before applying swap
        undoStack.push(new TimetableChange(
                section.getId(), parity, d1, p1, before1, d2, p2, before2, desc));

        // Perform swap and update day/period coordinates
        TimetableSlot newAt1 = before2.copy();
        newAt1.setDay(day1);
        newAt1.setPeriodIndex(p1);

        TimetableSlot newAt2 = before1.copy();
        newAt2.setDay(day2);
        newAt2.setPeriodIndex(p2);

        grid[d1][p1] = newAt1;
        grid[d2][p2] = newAt2;
    }

    /**
     * Pops the most recent TimetableChange from the Stack and restores both cells.
     */
    public TimetableChange undoLastEdit(DataStore store) {
        if (undoStack.isEmpty()) {
            return null;
        }
        TimetableChange change = undoStack.pop();
        Section section = store.findSectionById(change.getSectionId());
        if (section != null) {
            TimetableSlot[][] grid = section.getGrid(change.getWeekParity());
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

    public String peekUndoDescription() {
        return undoStack.isEmpty() ? "" : undoStack.peek().getDescription();
    }

    public void clearHistory() {
        undoStack.clear();
    }
}

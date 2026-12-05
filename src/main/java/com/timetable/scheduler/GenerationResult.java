package com.timetable.scheduler;

import java.util.ArrayList;
import java.util.List;

/**
 * Holds the outcome of a timetable generation run, including whether backtracking succeeded
 * or heuristic fallback was used, plus detailed reports of any unmet constraints.
 */
public class GenerationResult {
    private boolean success;
    private boolean usedHeuristicFallback;
    private int placedUnits;
    private int totalUnits;
    private long elapsedMillis;
    private final List<String> unmetConstraints = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private String summaryMessage = "";

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public boolean isUsedHeuristicFallback() {
        return usedHeuristicFallback;
    }

    public void setUsedHeuristicFallback(boolean usedHeuristicFallback) {
        this.usedHeuristicFallback = usedHeuristicFallback;
    }

    public int getPlacedUnits() {
        return placedUnits;
    }

    public void setPlacedUnits(int placedUnits) {
        this.placedUnits = placedUnits;
    }

    public int getTotalUnits() {
        return totalUnits;
    }

    public void setTotalUnits(int totalUnits) {
        this.totalUnits = totalUnits;
    }

    public long getElapsedMillis() {
        return elapsedMillis;
    }

    public void setElapsedMillis(long elapsedMillis) {
        this.elapsedMillis = elapsedMillis;
    }

    public List<String> getUnmetConstraints() {
        return unmetConstraints;
    }

    public List<String> getWarnings() {
        return warnings;
    }

    public String getSummaryMessage() {
        return summaryMessage;
    }

    public void setSummaryMessage(String summaryMessage) {
        this.summaryMessage = summaryMessage;
    }
}

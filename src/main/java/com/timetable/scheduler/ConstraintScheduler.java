package com.timetable.scheduler;

import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Section;
import com.timetable.model.Subject;
import com.timetable.model.TimetableConfig;
import com.timetable.model.TimetableSlot;
import com.timetable.model.Teacher;
import com.timetable.model.WeekParity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Constraint-based timetable scheduler:
 * 1. Builds placement tasks from all sections and their assigned subjects/teachers.
 * 2. Sorts tasks by polymorphic Subject.getPriority() (key subjects & labs first) and block size.
 * 3. Runs backtracking with candidate scoring (morning slots for key subjects, weekly spread, balanced load).
 * 4. Falls back to a heuristic solver with a retry limit if backtracking cannot find a full solution.
 * 5. Reports any unmet constraints clearly in GenerationResult.
 */
public class ConstraintScheduler {
    private static final int MAX_BACKTRACK_STEPS = 120_000;
    private static final int MAX_HEURISTIC_RETRIES = 25;

    private static class PlacementTask {
        final int sectionIdx;
        final Section section;
        final Subject subject;
        final int teacherIdx;
        final Teacher teacher;
        final WeekParity targetParity; // EVERY_WEEK, WEEK_A, or WEEK_B
        final int blockSize;
        final int priority;
        final int unitIndex;

        PlacementTask(int sectionIdx, Section section, Subject subject, int teacherIdx, Teacher teacher,
                      WeekParity targetParity, int blockSize, int priority, int unitIndex) {
            this.sectionIdx = sectionIdx;
            this.section = section;
            this.subject = subject;
            this.teacherIdx = teacherIdx;
            this.teacher = teacher;
            this.targetParity = targetParity;
            this.blockSize = blockSize;
            this.priority = priority;
            this.unitIndex = unitIndex;
        }
    }

    private static class Candidate {
        final int day;
        final int period;
        final int score;

        Candidate(int day, int period, int score) {
            this.day = day;
            this.period = period;
            this.score = score;
        }
    }

    private static class SolverState {
        final int numSections;
        final int numTeachers;
        final int days;
        final int periods;
        final TimetableConfig config;
        final Section[] sections;
        final Teacher[] teachers;

        final boolean[][][] secBusyA;
        final boolean[][][] secBusyB;
        final boolean[][][] teacherBusyA;
        final boolean[][][] teacherBusyB;
        final int[][] teacherDayLoadA;
        final int[][] teacherDayLoadB;
        final int[][] secDayLoadA;
        final int[][] secDayLoadB;
        final Map<String, int[]> secSubjDayCountA = new HashMap<>();
        final Map<String, int[]> secSubjDayCountB = new HashMap<>();

        final PlacementTask[] assignedTasks;
        final int[] assignedDay;
        final int[] assignedPeriod;
        int steps = 0;
        boolean stepLimitReached = false;

        SolverState(DataStore store, List<PlacementTask> tasks) {
            this.config = store.getConfig();
            this.days = config.getWorkingDays();
            this.periods = config.getPeriodsPerDay();
            this.sections = store.getSectionsArray();
            this.teachers = store.getTeachersArray();
            this.numSections = sections.length;
            this.numTeachers = teachers.length;

            this.secBusyA = new boolean[numSections][days][periods];
            this.secBusyB = new boolean[numSections][days][periods];
            this.teacherBusyA = new boolean[numTeachers][days][periods];
            this.teacherBusyB = new boolean[numTeachers][days][periods];
            this.teacherDayLoadA = new int[numTeachers][days];
            this.teacherDayLoadB = new int[numTeachers][days];
            this.secDayLoadA = new int[numSections][days];
            this.secDayLoadB = new int[numSections][days];

            for (int s = 0; s < numSections; s++) {
                for (int d = 0; d < days; d++) {
                    for (int p = 0; p < periods; p++) {
                        if (config.isBreakOrLunch(p)) {
                            secBusyA[s][d][p] = true;
                            secBusyB[s][d][p] = true;
                        }
                    }
                }
            }

            this.assignedTasks = tasks.toArray(new PlacementTask[0]);
            this.assignedDay = new int[assignedTasks.length];
            this.assignedPeriod = new int[assignedTasks.length];
            for (int i = 0; i < assignedTasks.length; i++) {
                assignedDay[i] = -1;
                assignedPeriod[i] = -1;
            }
        }
    }

    public GenerationResult generate(DataStore store, Consumer<String> progressCallback) {
        long startTime = System.currentTimeMillis();
        GenerationResult result = new GenerationResult();

        TimetableConfig config = store.getConfig();
        Section[] sections = store.getSectionsArray();
        Teacher[] teachers = store.getTeachersArray();

        if (sections.length == 0) {
            result.setSuccess(false);
            result.getUnmetConstraints().add("No sections configured. Please add at least one class/section.");
            result.setSummaryMessage("No sections available to schedule.");
            return result;
        }

        // Initialize fresh empty 2D grids for all sections
        for (Section sec : sections) {
            sec.initEmptyGrids(config.getWorkingDays(), config.getPeriodsPerDay(),
                    config.getBreakPeriodIndex(), config.getLunchPeriodIndex());
        }

        notify(progressCallback, "Preparing tasks and sorting by priority (key subjects & labs first)...");

        Map<String, Integer> teacherIndexMap = new HashMap<>();
        for (int i = 0; i < teachers.length; i++) {
            teacherIndexMap.put(teachers[i].getId().toUpperCase(), i);
        }

        List<PlacementTask> tasks = new ArrayList<>();
        int totalRequestedUnits = 0;

        for (int sIdx = 0; sIdx < sections.length; sIdx++) {
            Section sec = sections[sIdx];
            Map<String, String> map = sec.getSubjectTeacherMap();

            for (Map.Entry<String, String> entry : map.entrySet()) {
                String subjectCode = entry.getKey();
                String teacherId = entry.getValue();
                Subject subject = store.findSubjectByCode(subjectCode);
                if (subject == null) {
                    result.getUnmetConstraints().add(sec.getId() + ": Subject '" + subjectCode + "' not found in subject catalog.");
                    continue;
                }
                if (teacherId == null || teacherId.isBlank()) {
                    result.getUnmetConstraints().add(sec.getId() + " - " + subject.getCode()
                            + " (" + subject.getName() + "): No teacher assigned.");
                    continue;
                }
                Integer tIdxObj = teacherIndexMap.get(teacherId.trim().toUpperCase());
                if (tIdxObj == null) {
                    result.getUnmetConstraints().add(sec.getId() + " - " + subject.getCode()
                            + ": Assigned teacher '" + teacherId + "' does not exist.");
                    continue;
                }
                Teacher teacher = teachers[tIdxObj];
                int periodsPerWeek = subject.getPeriodsPerWeek();
                int blockSize = Math.max(1, subject.getBlockSize());
                int numBlocks = (int) Math.ceil((double) periodsPerWeek / blockSize);

                WeekParity targetParity = config.isAlternatingWeeksEnabled()
                        ? subject.getWeekParity()
                        : WeekParity.EVERY_WEEK;

                for (int u = 0; u < numBlocks; u++) {
                    int thisBlock = (u == numBlocks - 1 && periodsPerWeek % blockSize != 0)
                            ? (periodsPerWeek % blockSize)
                            : blockSize;
                    tasks.add(new PlacementTask(sIdx, sec, subject, tIdxObj, teacher,
                            targetParity, thisBlock, subject.getPriority(), u));
                    totalRequestedUnits++;
                }
            }
        }

        result.setTotalUnits(totalRequestedUnits);
        if (tasks.isEmpty()) {
            result.setSuccess(result.getUnmetConstraints().isEmpty());
            result.setPlacedUnits(0);
            result.setElapsedMillis(System.currentTimeMillis() - startTime);
            result.setSummaryMessage("No schedulable subject-teacher assignments found.");
            return result;
        }

        // Pre-calculate teacher total demand for tie-breaking (most constrained teacher first)
        Map<Integer, Integer> teacherDemand = new HashMap<>();
        for (PlacementTask task : tasks) {
            teacherDemand.put(task.teacherIdx, teacherDemand.getOrDefault(task.teacherIdx, 0) + task.blockSize);
        }

        tasks.sort(Comparator
                .comparingInt((PlacementTask t) -> -t.priority)
                .thenComparingInt(t -> t.targetParity == WeekParity.EVERY_WEEK ? 0 : 1)
                .thenComparingInt(t -> -t.blockSize)
                .thenComparingInt(t -> -teacherDemand.getOrDefault(t.teacherIdx, 0))
                .thenComparing(t -> t.section.getId())
                .thenComparing(t -> t.subject.getCode()));

        // Phase 1: Exact Backtracking
        notify(progressCallback, "Running constraint-based backtracking solver for " + tasks.size() + " lesson blocks...");
        SolverState backtrackState = new SolverState(store, tasks);
        boolean solvedAll = backtrack(backtrackState, 0, true);

        SolverState winningState = backtrackState;
        boolean usedFallback = false;

        if (!solvedAll) {
            // Phase 2: Heuristic solver with retry limit
            usedFallback = true;
            notify(progressCallback, "Backtracking did not complete cleanly; running heuristic fallback (up to "
                    + MAX_HEURISTIC_RETRIES + " retries)...");
            SolverState bestHeuristic = runHeuristicFallback(store, tasks, progressCallback);
            winningState = bestHeuristic;
        }

        // Apply winning assignments into Section 2D TimetableSlot[][] grids
        int placedCount = 0;
        List<PlacementTask> unplacedTasks = new ArrayList<>();
        for (int i = 0; i < winningState.assignedTasks.length; i++) {
            PlacementTask task = winningState.assignedTasks[i];
            int d = winningState.assignedDay[i];
            int p = winningState.assignedPeriod[i];
            if (d >= 0 && p >= 0) {
                applyTaskToSectionGrids(task, d, p, config);
                placedCount++;
            } else {
                unplacedTasks.add(task);
            }
        }

        // If alternating weeks is disabled, mirror weekAGrid into weekBGrid as standard repeating schedule
        if (!config.isAlternatingWeeksEnabled()) {
            for (Section sec : sections) {
                TimetableSlot[][] aGrid = sec.getWeekAGrid();
                TimetableSlot[][] bCopy = new TimetableSlot[aGrid.length][aGrid[0].length];
                for (int d = 0; d < aGrid.length; d++) {
                    for (int p = 0; p < aGrid[d].length; p++) {
                        bCopy[d][p] = aGrid[d][p].copy();
                    }
                }
                sec.setWeekBGrid(bCopy);
            }
        }

        // Diagnose any unplaced tasks clearly
        for (PlacementTask unplaced : unplacedTasks) {
            String reason = diagnoseFailure(winningState, unplaced);
            result.getUnmetConstraints().add(unplaced.section.getId() + " - "
                    + unplaced.subject.getCode() + " (" + unplaced.subject.getName()
                    + ", Teacher: " + unplaced.teacher.getId() + ", "
                    + unplaced.targetParity.getDisplayName() + ", block " + unplaced.blockSize
                    + "): " + reason);
        }

        // Check soft constraint notices (e.g., key subjects placed in afternoon)
        for (int i = 0; i < winningState.assignedTasks.length; i++) {
            PlacementTask task = winningState.assignedTasks[i];
            int p = winningState.assignedPeriod[i];
            if (p >= 0 && task.subject.isKeySubject() && p > config.getMorningPeriodCutoff()) {
                result.getWarnings().add(task.section.getId() + " " + task.subject.getCode()
                        + " (Key Subject) placed in afternoon slot P" + (p + 1)
                        + " on " + Day.values()[winningState.assignedDay[i]].getShortName() + ".");
            }
        }

        result.setPlacedUnits(placedCount);
        result.setUsedHeuristicFallback(usedFallback);
        result.setSuccess(result.getUnmetConstraints().isEmpty());
        result.setElapsedMillis(System.currentTimeMillis() - startTime);

        String modeLabel = usedFallback ? "Heuristic Fallback" : "Backtracking";
        if (result.isSuccess()) {
            result.setSummaryMessage("Generated conflict-free timetable via " + modeLabel + ": "
                    + placedCount + "/" + totalRequestedUnits + " blocks placed in "
                    + result.getElapsedMillis() + " ms.");
        } else {
            result.setSummaryMessage("Completed via " + modeLabel + " with partial constraints: "
                    + placedCount + "/" + totalRequestedUnits + " blocks placed, "
                    + result.getUnmetConstraints().size() + " unmet constraint(s).");
        }
        notify(progressCallback, result.getSummaryMessage());
        return result;
    }

    private boolean backtrack(SolverState state, int idx, boolean enforceDailySubjectCap) {
        if (idx == state.assignedTasks.length) {
            return true;
        }
        state.steps++;
        if (state.steps > MAX_BACKTRACK_STEPS) {
            state.stepLimitReached = true;
            return false;
        }

        PlacementTask task = state.assignedTasks[idx];
        List<Candidate> candidates = generateCandidates(state, task, enforceDailySubjectCap, null, 0);

        for (Candidate c : candidates) {
            placeTaskInState(state, idx, task, c.day, c.period);
            if (backtrack(state, idx + 1, enforceDailySubjectCap)) {
                return true;
            }
            removeTaskFromState(state, idx, task, c.day, c.period);
            if (state.stepLimitReached) {
                return false;
            }
        }
        return false;
    }

    private SolverState runHeuristicFallback(DataStore store, List<PlacementTask> originalTasks,
                                             Consumer<String> progressCallback) {
        SolverState bestState = null;
        int bestPlaced = -1;
        int bestScore = Integer.MIN_VALUE;
        Random rng = new Random(42L);

        for (int attempt = 0; attempt < MAX_HEURISTIC_RETRIES; attempt++) {
            List<PlacementTask> ordered = new ArrayList<>(originalTasks);
            if (attempt > 0) {
                // Slightly perturb tasks within the same priority band to escape local minima
                ordered.sort((a, b) -> {
                    int pCmp = Integer.compare(b.priority, a.priority);
                    if (pCmp != 0) {
                        return pCmp;
                    }
                    int parityCmp = Integer.compare(
                            a.targetParity == WeekParity.EVERY_WEEK ? 0 : 1,
                            b.targetParity == WeekParity.EVERY_WEEK ? 0 : 1);
                    if (parityCmp != 0) {
                        return parityCmp;
                    }
                    return rng.nextInt(3) - 1;
                });
            }

            SolverState state = new SolverState(store, ordered);
            int placed = 0;
            int totalScore = 0;
            List<Integer> unplacedIndices = new ArrayList<>();

            // Pass 1: Place while respecting max-2-per-day subject spread
            for (int i = 0; i < state.assignedTasks.length; i++) {
                PlacementTask task = state.assignedTasks[i];
                List<Candidate> candidates = generateCandidates(state, task, true, rng, attempt == 0 ? 0 : 8);
                if (!candidates.isEmpty()) {
                    Candidate chosen = candidates.get(0);
                    placeTaskInState(state, i, task, chosen.day, chosen.period);
                    placed++;
                    totalScore += chosen.score;
                } else {
                    unplacedIndices.add(i);
                }
            }

            // Pass 2: For any unplaced tasks, allow >2 of same subject on a day if hard constraints still hold
            for (int i : unplacedIndices) {
                PlacementTask task = state.assignedTasks[i];
                List<Candidate> relaxed = generateCandidates(state, task, false, rng, 4);
                if (!relaxed.isEmpty()) {
                    Candidate chosen = relaxed.get(0);
                    placeTaskInState(state, i, task, chosen.day, chosen.period);
                    placed++;
                    totalScore += chosen.score - 30;
                }
            }

            if (placed > bestPlaced || (placed == bestPlaced && totalScore > bestScore)) {
                bestPlaced = placed;
                bestScore = totalScore;
                bestState = state;
            }
            if (placed == originalTasks.size()) {
                notify(progressCallback, "Heuristic retry #" + (attempt + 1) + " placed all " + placed + " blocks.");
                break;
            }
        }
        return bestState;
    }

    private List<Candidate> generateCandidates(SolverState state, PlacementTask task,
                                               boolean enforceDailySubjectCap,
                                               Random rng, int jitter) {
        List<Candidate> candidates = new ArrayList<>();
        boolean checkA = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_A;
        boolean checkB = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_B;
        String key = task.sectionIdx + ":" + task.subject.getCode();

        for (int d = 0; d < state.days; d++) {
            int subjCountA = state.secSubjDayCountA.getOrDefault(key, new int[state.days])[d];
            int subjCountB = state.secSubjDayCountB.getOrDefault(key, new int[state.days])[d];
            int maxDailyForSubj = Math.max(2, task.blockSize);

            if (enforceDailySubjectCap) {
                if ((checkA && subjCountA + task.blockSize > maxDailyForSubj)
                        || (checkB && subjCountB + task.blockSize > maxDailyForSubj)) {
                    continue;
                }
            }

            // Teacher maxPeriodsPerDay check
            if (checkA && state.teacherDayLoadA[task.teacherIdx][d] + task.blockSize > task.teacher.getMaxPeriodsPerDay()) {
                continue;
            }
            if (checkB && state.teacherDayLoadB[task.teacherIdx][d] + task.blockSize > task.teacher.getMaxPeriodsPerDay()) {
                continue;
            }

            for (int p = 0; p <= state.periods - task.blockSize; p++) {
                if (!canPlaceBlock(state, task, d, p, checkA, checkB)) {
                    continue;
                }
                int score = scorePlacement(state, task, d, p, checkA, checkB, subjCountA, subjCountB);
                if (rng != null && jitter > 0) {
                    score += rng.nextInt(jitter * 2 + 1) - jitter;
                }
                candidates.add(new Candidate(d, p, score));
            }
        }

        candidates.sort((c1, c2) -> Integer.compare(c2.score, c1.score));
        return candidates;
    }

    private boolean canPlaceBlock(SolverState state, PlacementTask task, int d, int p,
                                  boolean checkA, boolean checkB) {
        for (int offset = 0; offset < task.blockSize; offset++) {
            int slotP = p + offset;
            if (state.config.isBreakOrLunch(slotP)) {
                return false;
            }
            if (task.teacher.isUnavailable(d, slotP)) {
                return false;
            }
            if (checkA) {
                if (state.secBusyA[task.sectionIdx][d][slotP] || state.teacherBusyA[task.teacherIdx][d][slotP]) {
                    return false;
                }
            }
            if (checkB) {
                if (state.secBusyB[task.sectionIdx][d][slotP] || state.teacherBusyB[task.teacherIdx][d][slotP]) {
                    return false;
                }
            }
        }
        return true;
    }

    private int scorePlacement(SolverState state, PlacementTask task, int d, int p,
                               boolean checkA, boolean checkB, int subjCountA, int subjCountB) {
        int score = 0;
        boolean inMorning = (p + task.blockSize - 1) <= state.config.getMorningPeriodCutoff();

        if (task.subject.isKeySubject()) {
            score += inMorning ? 60 : -25;
            // Extra preference for very early morning slots (P1/P2)
            score += Math.max(0, 12 - p * 3);
        } else if (task.blockSize == 2) {
            // Labs work nicely in late morning or afternoon blocks
            score += inMorning ? 10 : 18;
        } else {
            score += inMorning ? 5 : 10;
        }

        // Strongly reward spreading across distinct days
        int existingOnDay = Math.max(checkA ? subjCountA : 0, checkB ? subjCountB : 0);
        if (existingOnDay == 0) {
            score += 45;
        } else if (existingOnDay == 1) {
            score += 5;
        } else {
            score -= 35;
        }

        // Balance daily load for the section and teacher
        int secLoad = Math.max(checkA ? state.secDayLoadA[task.sectionIdx][d] : 0,
                checkB ? state.secDayLoadB[task.sectionIdx][d] : 0);
        int tLoad = Math.max(checkA ? state.teacherDayLoadA[task.teacherIdx][d] : 0,
                checkB ? state.teacherDayLoadB[task.teacherIdx][d] : 0);
        score -= secLoad * 4;
        score -= tLoad * 3;

        // If alternating Week A/B, prefer matching an opposite-week occupied slot so rotating electives/labs align cleanly
        if (task.targetParity == WeekParity.WEEK_A && state.secBusyB[task.sectionIdx][d][p]) {
            score += 12;
        } else if (task.targetParity == WeekParity.WEEK_B && state.secBusyA[task.sectionIdx][d][p]) {
            score += 12;
        }

        return score;
    }

    private void placeTaskInState(SolverState state, int taskIdx, PlacementTask task, int d, int p) {
        state.assignedDay[taskIdx] = d;
        state.assignedPeriod[taskIdx] = p;
        boolean applyA = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_A;
        boolean applyB = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_B;
        String key = task.sectionIdx + ":" + task.subject.getCode();

        for (int offset = 0; offset < task.blockSize; offset++) {
            int slotP = p + offset;
            if (applyA) {
                state.secBusyA[task.sectionIdx][d][slotP] = true;
                state.teacherBusyA[task.teacherIdx][d][slotP] = true;
            }
            if (applyB) {
                state.secBusyB[task.sectionIdx][d][slotP] = true;
                state.teacherBusyB[task.teacherIdx][d][slotP] = true;
            }
        }
        if (applyA) {
            state.teacherDayLoadA[task.teacherIdx][d] += task.blockSize;
            state.secDayLoadA[task.sectionIdx][d] += task.blockSize;
            state.secSubjDayCountA.computeIfAbsent(key, k -> new int[state.days])[d] += task.blockSize;
        }
        if (applyB) {
            state.teacherDayLoadB[task.teacherIdx][d] += task.blockSize;
            state.secDayLoadB[task.sectionIdx][d] += task.blockSize;
            state.secSubjDayCountB.computeIfAbsent(key, k -> new int[state.days])[d] += task.blockSize;
        }
    }

    private void removeTaskFromState(SolverState state, int taskIdx, PlacementTask task, int d, int p) {
        state.assignedDay[taskIdx] = -1;
        state.assignedPeriod[taskIdx] = -1;
        boolean applyA = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_A;
        boolean applyB = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_B;
        String key = task.sectionIdx + ":" + task.subject.getCode();

        for (int offset = 0; offset < task.blockSize; offset++) {
            int slotP = p + offset;
            if (applyA) {
                state.secBusyA[task.sectionIdx][d][slotP] = false;
                state.teacherBusyA[task.teacherIdx][d][slotP] = false;
            }
            if (applyB) {
                state.secBusyB[task.sectionIdx][d][slotP] = false;
                state.teacherBusyB[task.teacherIdx][d][slotP] = false;
            }
        }
        if (applyA) {
            state.teacherDayLoadA[task.teacherIdx][d] -= task.blockSize;
            state.secDayLoadA[task.sectionIdx][d] -= task.blockSize;
            state.secSubjDayCountA.get(key)[d] -= task.blockSize;
        }
        if (applyB) {
            state.teacherDayLoadB[task.teacherIdx][d] -= task.blockSize;
            state.secDayLoadB[task.sectionIdx][d] -= task.blockSize;
            state.secSubjDayCountB.get(key)[d] -= task.blockSize;
        }
    }

    private void applyTaskToSectionGrids(PlacementTask task, int d, int p, TimetableConfig config) {
        Day day = Day.activeDays(config.getWorkingDays())[d];
        boolean applyA = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_A;
        boolean applyB = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_B;

        for (int offset = 0; offset < task.blockSize; offset++) {
            int slotP = p + offset;
            TimetableSlot slot = new TimetableSlot(day, slotP, task.section.getId(), TimetableSlot.SlotKind.REGULAR);
            slot.setSubjectCode(task.subject.getCode());
            slot.setSubjectName(task.subject.getName());
            slot.setSubjectType(task.subject.getType());
            slot.setTeacherId(task.teacher.getId());
            slot.setTeacherName(task.teacher.getName());
            slot.setKeySubject(task.subject.isKeySubject());
            slot.setLabPart(task.blockSize == 2 ? (offset + 1) : 0);
            slot.setWeekParity(task.targetParity);

            if (applyA) {
                task.section.getWeekAGrid()[d][slotP] = slot.copy();
            }
            if (applyB) {
                task.section.getWeekBGrid()[d][slotP] = slot.copy();
            }
        }
    }

    private String diagnoseFailure(SolverState state, PlacementTask task) {
        boolean checkA = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_A;
        boolean checkB = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_B;
        int secFree = 0;
        int teacherCapFree = 0;
        int overlapFree = 0;

        for (int d = 0; d < state.days; d++) {
            boolean teacherHasCap = (!checkA || state.teacherDayLoadA[task.teacherIdx][d] + task.blockSize <= task.teacher.getMaxPeriodsPerDay())
                    && (!checkB || state.teacherDayLoadB[task.teacherIdx][d] + task.blockSize <= task.teacher.getMaxPeriodsPerDay());
            if (teacherHasCap) {
                teacherCapFree++;
            }
            for (int p = 0; p <= state.periods - task.blockSize; p++) {
                boolean sOk = true;
                boolean tOk = true;
                for (int off = 0; off < task.blockSize; off++) {
                    int sp = p + off;
                    if (state.config.isBreakOrLunch(sp)) {
                        sOk = false;
                        break;
                    }
                    if ((checkA && state.secBusyA[task.sectionIdx][d][sp])
                            || (checkB && state.secBusyB[task.sectionIdx][d][sp])) {
                        sOk = false;
                    }
                    if (task.teacher.isUnavailable(d, sp)
                            || (checkA && state.teacherBusyA[task.teacherIdx][d][sp])
                            || (checkB && state.teacherBusyB[task.teacherIdx][d][sp])) {
                        tOk = false;
                    }
                }
                if (sOk) {
                    secFree++;
                }
                if (sOk && tOk && teacherHasCap) {
                    overlapFree++;
                }
            }
        }
        if (secFree == 0) {
            return task.blockSize == 2
                    ? "No 2 consecutive non-break periods left in section."
                    : "No free teaching periods left in section.";
        }
        if (teacherCapFree == 0) {
            return "Teacher " + task.teacher.getId() + " reached max periods/day ("
                    + task.teacher.getMaxPeriodsPerDay() + ") on all working days.";
        }
        if (overlapFree == 0) {
            return "No simultaneous free slot between section " + task.section.getId()
                    + " and teacher " + task.teacher.getId() + " (clash/unavailability).";
        }
        return "Constraint bottleneck during allocation.";
    }

    private void notify(Consumer<String> cb, String message) {
        if (cb != null) {
            cb.accept(message);
        }
    }
}

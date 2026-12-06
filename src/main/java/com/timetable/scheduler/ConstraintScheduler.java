package com.timetable.scheduler;

import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Section;
import com.timetable.model.Subject;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;
import com.timetable.model.TimetableSlot;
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
 * 1. Pre-checks total demand vs capacity per teacher and per section BEFORE generating.
 * 2. Splits subjects into placement tasks (respecting lab 2-consecutive + optional 1-period split)
 *    and sorts by polymorphic priority (key subjects & labs first) and teacher demand.
 * 3. Solves via backtracking with retry/step limit, enforcing:
 *    - zero teacher clashes across sections
 *    - zero section clashes
 *    - break/lunch never scheduled
 *    - teacher unavailable slots & maxPeriodsPerDay respected
 *    - labs occupy 2 consecutive teaching periods without crossing break/lunch
 *    - at most 2 periods per day per subject per section, spread across the week
 *    - key subjects placed in earlier morning periods when possible
 * 4. Falls back to a heuristic solver with retry limit + 1-hop ejection repair if needed.
 * 5. Reports clearly which constraints could not be met and why.
 */
public class ConstraintScheduler {
    private static final int MAX_BACKTRACK_STEPS = 200_000;
    private static final int MAX_HEURISTIC_RETRIES = 60;

    private static class PlacementTask {
        final int sectionIdx;
        final Section section;
        final Subject subject;
        final int teacherIdx;
        final Teacher teacher;
        final WeekParity targetParity;
        final int blockSize;
        final int priority;
        final int unitIndex;
        final boolean isConsecutiveLabBlock;

        PlacementTask(int sectionIdx, Section section, Subject subject, int teacherIdx, Teacher teacher,
                      WeekParity targetParity, int blockSize, int priority, int unitIndex, boolean isConsecutiveLabBlock) {
            this.sectionIdx = sectionIdx;
            this.section = section;
            this.subject = subject;
            this.teacherIdx = teacherIdx;
            this.teacher = teacher;
            this.targetParity = targetParity;
            this.blockSize = blockSize;
            this.priority = priority;
            this.unitIndex = unitIndex;
            this.isConsecutiveLabBlock = isConsecutiveLabBlock;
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

    /**
     * Pre-generation feasibility check comparing total demand against available slots
     * for every section and every teacher before running the solver.
     */
    public List<String> checkDemandVsCapacity(DataStore store) {
        List<String> issues = new ArrayList<>();
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        int teachingPerDay = config.getTeachingPeriodsPerDay();
        int sectionWeeklyCapacity = teachingPerDay * days;
        boolean alt = config.isAlternatingWeeksEnabled();

        int consecutivePairsPerDay = 0;
        for (int p = 0; p < periods - 1; p++) {
            if (!config.isBreakOrLunch(p) && !config.isBreakOrLunch(p + 1)) {
                consecutivePairsPerDay++;
            }
        }

        Map<String, Integer> teacherDemandA = new HashMap<>();
        Map<String, Integer> teacherDemandB = new HashMap<>();

        for (Section sec : store.getSectionsArray()) {
            int secDemandA = 0;
            int secDemandB = 0;
            int labBlocksA = 0;
            int labBlocksB = 0;

            for (Map.Entry<String, String> entry : sec.getSubjectTeacherMap().entrySet()) {
                String code = entry.getKey();
                String tid = entry.getValue();
                Subject sub = store.findSubjectByCode(code);
                if (sub == null) {
                    issues.add(sec.getDisplayName() + ": Subject '" + code + "' not found in subject catalog.");
                    continue;
                }
                int req = sec.getRequiredPeriods(sub);
                WeekParity parity = alt ? sub.getWeekParity() : WeekParity.EVERY_WEEK;
                boolean inA = parity == WeekParity.EVERY_WEEK || parity == WeekParity.WEEK_A;
                boolean inB = parity == WeekParity.EVERY_WEEK || parity == WeekParity.WEEK_B;

                if (inA) {
                    secDemandA += req;
                    if (sub.getBlockSize() == 2) {
                        labBlocksA += req / 2;
                    }
                }
                if (inB) {
                    secDemandB += req;
                    if (sub.getBlockSize() == 2) {
                        labBlocksB += req / 2;
                    }
                }

                if (tid == null || tid.isBlank()) {
                    issues.add(sec.getDisplayName() + " - " + sub.getName() + " (" + sub.getCode()
                            + "): No teacher assigned.");
                } else {
                    Teacher t = store.findTeacherById(tid);
                    if (t == null) {
                        issues.add(sec.getDisplayName() + " - " + sub.getCode()
                                + ": Assigned teacher '" + tid + "' does not exist.");
                    } else {
                        if (inA) {
                            teacherDemandA.put(t.getId(), teacherDemandA.getOrDefault(t.getId(), 0) + req);
                        }
                        if (inB) {
                            teacherDemandB.put(t.getId(), teacherDemandB.getOrDefault(t.getId(), 0) + req);
                        }
                    }
                }
            }

            int maxSecDemand = Math.max(secDemandA, secDemandB);
            if (maxSecDemand > sectionWeeklyCapacity) {
                issues.add("Section " + sec.getDisplayName() + " needs " + maxSecDemand
                        + " periods/week, but only " + sectionWeeklyCapacity + " teaching slots exist ("
                        + days + " days x " + teachingPerDay + " periods/day).");
            }
            int maxLabBlocks = Math.max(labBlocksA, labBlocksB);
            if (maxLabBlocks > consecutivePairsPerDay * days) {
                issues.add("Section " + sec.getDisplayName() + " needs " + maxLabBlocks
                        + " consecutive lab blocks, exceeding available non-break pairs ("
                        + (consecutivePairsPerDay * days) + ").");
            }
        }

        for (Teacher t : store.getTeachersArray()) {
            int demandA = teacherDemandA.getOrDefault(t.getId(), 0);
            int demandB = teacherDemandB.getOrDefault(t.getId(), 0);
            int peakDemand = Math.max(demandA, demandB);
            int effectiveSlots = 0;
            int unavailableTeachingSlots = 0;
            for (int d = 0; d < days; d++) {
                int availOnDay = 0;
                for (int p = 0; p < periods; p++) {
                    if (!config.isBreakOrLunch(p)) {
                        if (t.isUnavailable(d, p)) {
                            unavailableTeachingSlots++;
                        } else {
                            availOnDay++;
                        }
                    }
                }
                effectiveSlots += Math.min(t.getMaxPeriodsPerDay(), availOnDay);
            }
            if (peakDemand > effectiveSlots) {
                issues.add("Teacher " + t.getId() + " (" + t.getName() + ") needs " + peakDemand
                        + " periods/week, but only " + effectiveSlots + " slots exist (max "
                        + t.getMaxPeriodsPerDay() + "/day x " + days + " days, "
                        + unavailableTeachingSlots + " unavailable).");
            }
        }
        return issues;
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

        notify(progressCallback, "Checking demand vs capacity across sections and teachers...");
        List<String> capacityIssues = checkDemandVsCapacity(store);
        result.getUnmetConstraints().addAll(capacityIssues);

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
                if (subject == null || teacherId == null || teacherId.isBlank()) {
                    continue;
                }
                Integer tIdxObj = teacherIndexMap.get(teacherId.trim().toUpperCase());
                if (tIdxObj == null) {
                    continue;
                }
                Teacher teacher = teachers[tIdxObj];
                int periodsPerWeek = sec.getRequiredPeriods(subject);
                int blockSize = Math.max(1, subject.getBlockSize());
                int numBlocks = (int) Math.ceil((double) periodsPerWeek / blockSize);

                WeekParity targetParity = config.isAlternatingWeeksEnabled()
                        ? subject.getWeekParity()
                        : WeekParity.EVERY_WEEK;

                for (int u = 0; u < numBlocks; u++) {
                    int thisBlock = (u == numBlocks - 1 && periodsPerWeek % blockSize != 0)
                            ? (periodsPerWeek % blockSize)
                            : blockSize;
                    boolean consecutiveLab = (blockSize == 2 && thisBlock == 2);
                    int priority = subject.getPriority();
                    tasks.add(new PlacementTask(sIdx, sec, subject, tIdxObj, teacher,
                            targetParity, thisBlock, priority, u, consecutiveLab));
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

        // Pre-calculate teacher & section total demand for MRV ordering
        Map<Integer, Integer> teacherDemand = new HashMap<>();
        Map<Integer, Integer> sectionDemand = new HashMap<>();
        for (PlacementTask task : tasks) {
            teacherDemand.put(task.teacherIdx, teacherDemand.getOrDefault(task.teacherIdx, 0) + task.blockSize);
            sectionDemand.put(task.sectionIdx, sectionDemand.getOrDefault(task.sectionIdx, 0) + task.blockSize);
        }

        tasks.sort(Comparator
                .comparingInt((PlacementTask t) -> -t.priority)
                .thenComparingInt(t -> -t.blockSize)
                .thenComparingInt(t -> t.targetParity == WeekParity.EVERY_WEEK ? 0 : 1)
                .thenComparingInt(t -> -teacherDemand.getOrDefault(t.teacherIdx, 0))
                .thenComparingInt(t -> -sectionDemand.getOrDefault(t.sectionIdx, 0))
                .thenComparing(t -> t.section.getId())
                .thenComparing(t -> t.subject.getCode()));

        notify(progressCallback, "Running constraint-based backtracking solver for " + tasks.size() + " lesson blocks...");
        SolverState backtrackState = new SolverState(store, tasks);
        boolean solvedAll = capacityIssues.isEmpty() && backtrack(backtrackState, 0);

        SolverState winningState = backtrackState;
        boolean usedFallback = false;

        if (!solvedAll) {
            usedFallback = true;
            notify(progressCallback, "Running heuristic solver with retry limit (" + MAX_HEURISTIC_RETRIES + " retries)...");
            winningState = runHeuristicFallback(store, tasks, progressCallback);
        }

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

        for (PlacementTask unplaced : unplacedTasks) {
            String reason = diagnoseFailure(winningState, unplaced);
            String msg = unplaced.section.getDisplayName() + " - "
                    + unplaced.subject.getName() + " (" + unplaced.subject.getCode()
                    + ", Teacher: " + unplaced.teacher.getName() + " [" + unplaced.teacher.getId() + "]"
                    + ", block " + unplaced.blockSize + "): " + reason;
            if (!result.getUnmetConstraints().contains(msg)) {
                result.getUnmetConstraints().add(msg);
            }
        }

        for (int i = 0; i < winningState.assignedTasks.length; i++) {
            PlacementTask task = winningState.assignedTasks[i];
            int p = winningState.assignedPeriod[i];
            if (p >= 0 && task.subject.isKeySubject() && p > config.getMorningPeriodCutoff()) {
                result.getWarnings().add(task.section.getDisplayName() + " " + task.subject.getName()
                        + " (Key Subject) placed at " + config.getPeriodHeader(p)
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
            result.setSummaryMessage("Completed via " + modeLabel + " with unmet constraints: "
                    + placedCount + "/" + totalRequestedUnits + " blocks placed, "
                    + result.getUnmetConstraints().size() + " issue(s) reported.");
        }
        notify(progressCallback, result.getSummaryMessage());
        return result;
    }

    private boolean backtrack(SolverState state, int idx) {
        if (idx == state.assignedTasks.length) {
            return true;
        }
        state.steps++;
        if (state.steps > MAX_BACKTRACK_STEPS) {
            state.stepLimitReached = true;
            return false;
        }

        PlacementTask task = state.assignedTasks[idx];
        List<Candidate> candidates = generateCandidates(state, task, null, 0);
        if (candidates.isEmpty()) {
            return false;
        }

        for (Candidate c : candidates) {
            placeTaskInState(state, idx, task, c.day, c.period);
            if (backtrack(state, idx + 1)) {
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
                ordered.sort((a, b) -> {
                    int pCmp = Integer.compare(b.priority, a.priority);
                    if (pCmp != 0) {
                        return pCmp;
                    }
                    int blkCmp = Integer.compare(b.blockSize, a.blockSize);
                    if (blkCmp != 0) {
                        return blkCmp;
                    }
                    return rng.nextInt(3) - 1;
                });
            }

            SolverState state = new SolverState(store, ordered);
            int placed = 0;
            int totalScore = 0;
            List<Integer> unplaced = new ArrayList<>();

            for (int i = 0; i < state.assignedTasks.length; i++) {
                PlacementTask task = state.assignedTasks[i];
                List<Candidate> candidates = generateCandidates(state, task, rng, attempt == 0 ? 0 : 8);
                if (!candidates.isEmpty()) {
                    Candidate chosen = candidates.get(0);
                    placeTaskInState(state, i, task, chosen.day, chosen.period);
                    placed++;
                    totalScore += chosen.score;
                } else {
                    unplaced.add(i);
                }
            }

            // 1-hop ejection repair pass for any remaining unplaced task
            if (!unplaced.isEmpty()) {
                for (int uIdx : unplaced) {
                    if (trySingleSwapRepair(state, uIdx)) {
                        placed++;
                    }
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

    /**
     * Attempts to free a valid slot for unplaced task uIdx by relocating a single-period
     * blocking task in the same section or teacher to another valid slot.
     */
    private boolean trySingleSwapRepair(SolverState state, int uIdx) {
        PlacementTask target = state.assignedTasks[uIdx];
        boolean checkA = target.targetParity == WeekParity.EVERY_WEEK || target.targetParity == WeekParity.WEEK_A;
        boolean checkB = target.targetParity == WeekParity.EVERY_WEEK || target.targetParity == WeekParity.WEEK_B;
        String key = target.sectionIdx + ":" + target.subject.getCode();

        for (int d = 0; d < state.days; d++) {
            int subjA = state.secSubjDayCountA.getOrDefault(key, new int[state.days])[d];
            int subjB = state.secSubjDayCountB.getOrDefault(key, new int[state.days])[d];
            if ((checkA && subjA + target.blockSize > 2) || (checkB && subjB + target.blockSize > 2)) {
                continue;
            }
            if (checkA && state.teacherDayLoadA[target.teacherIdx][d] + target.blockSize > target.teacher.getMaxPeriodsPerDay()) {
                continue;
            }
            if (checkB && state.teacherDayLoadB[target.teacherIdx][d] + target.blockSize > target.teacher.getMaxPeriodsPerDay()) {
                continue;
            }
            for (int p = 0; p <= state.periods - target.blockSize; p++) {
                boolean breakOrUnavail = false;
                for (int off = 0; off < target.blockSize; off++) {
                    if (state.config.isBreakOrLunch(p + off) || target.teacher.isUnavailable(d, p + off)) {
                        breakOrUnavail = true;
                        break;
                    }
                }
                if (breakOrUnavail) {
                    continue;
                }
                // Find single blocker if target.blockSize == 1
                if (target.blockSize != 1) {
                    continue;
                }
                int blockerIdx = findSingleBlocker(state, target, d, p, checkA, checkB);
                if (blockerIdx >= 0) {
                    PlacementTask blocker = state.assignedTasks[blockerIdx];
                    int bd = state.assignedDay[blockerIdx];
                    int bp = state.assignedPeriod[blockerIdx];
                    if (blocker.blockSize == 1) {
                        removeTaskFromState(state, blockerIdx, blocker, bd, bp);
                        if (canPlaceBlock(state, target, d, p, checkA, checkB)) {
                            List<Candidate> altForBlocker = generateCandidates(state, blocker, null, 0);
                            for (Candidate alt : altForBlocker) {
                                if (!(alt.day == d && alt.period == p)) {
                                    placeTaskInState(state, blockerIdx, blocker, alt.day, alt.period);
                                    placeTaskInState(state, uIdx, target, d, p);
                                    return true;
                                }
                            }
                        }
                        placeTaskInState(state, blockerIdx, blocker, bd, bp);
                    }
                }
            }
        }
        return false;
    }

    private int findSingleBlocker(SolverState state, PlacementTask target, int d, int p,
                                  boolean checkA, boolean checkB) {
        int found = -1;
        for (int i = 0; i < state.assignedTasks.length; i++) {
            int ad = state.assignedDay[i];
            int ap = state.assignedPeriod[i];
            if (ad != d || ap < 0) {
                continue;
            }
            PlacementTask other = state.assignedTasks[i];
            if (p < ap || p >= ap + other.blockSize) {
                continue;
            }
            boolean parityOverlap = (checkA && (other.targetParity == WeekParity.EVERY_WEEK || other.targetParity == WeekParity.WEEK_A))
                    || (checkB && (other.targetParity == WeekParity.EVERY_WEEK || other.targetParity == WeekParity.WEEK_B));
            if (!parityOverlap) {
                continue;
            }
            if (other.sectionIdx == target.sectionIdx || other.teacherIdx == target.teacherIdx) {
                if (found >= 0) {
                    return -1; // More than 1 blocker
                }
                found = i;
            }
        }
        return found;
    }

    private List<Candidate> generateCandidates(SolverState state, PlacementTask task,
                                               Random rng, int jitter) {
        List<Candidate> candidates = new ArrayList<>();
        boolean checkA = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_A;
        boolean checkB = task.targetParity == WeekParity.EVERY_WEEK || task.targetParity == WeekParity.WEEK_B;
        String key = task.sectionIdx + ":" + task.subject.getCode();

        for (int d = 0; d < state.days; d++) {
            int subjCountA = state.secSubjDayCountA.getOrDefault(key, new int[state.days])[d];
            int subjCountB = state.secSubjDayCountB.getOrDefault(key, new int[state.days])[d];
            // Hard rule: at most 2 periods per day per subject per section
            if ((checkA && subjCountA + task.blockSize > 2)
                    || (checkB && subjCountB + task.blockSize > 2)) {
                continue;
            }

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
            score += inMorning ? 70 : -30;
            score += Math.max(0, 18 - p * 4); // Strongly prefer earlier periods (P1, P2, P3)
        } else if (task.blockSize == 2) {
            score += inMorning ? 10 : 18;
        } else {
            score += inMorning ? 6 : 12;
        }

        int existingOnDay = Math.max(checkA ? subjCountA : 0, checkB ? subjCountB : 0);
        if (existingOnDay == 0) {
            score += 50; // Spread across the week
        } else if (existingOnDay == 1) {
            score += 4;
        } else {
            score -= 40;
        }

        int secLoad = Math.max(checkA ? state.secDayLoadA[task.sectionIdx][d] : 0,
                checkB ? state.secDayLoadB[task.sectionIdx][d] : 0);
        int tLoad = Math.max(checkA ? state.teacherDayLoadA[task.teacherIdx][d] : 0,
                checkB ? state.teacherDayLoadB[task.teacherIdx][d] : 0);
        score -= secLoad * 4;
        score -= tLoad * 3;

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
            slot.setLabPart(task.isConsecutiveLabBlock ? (offset + 1) : 0);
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
            return "No simultaneous free slot between section " + task.section.getStandardLabel()
                    + " and teacher " + task.teacher.getName() + " (clash or unavailability).";
        }
        return "Constraint bottleneck (e.g. max 2 periods/day per subject or overlapping teacher schedules).";
    }

    private void notify(Consumer<String> cb, String message) {
        if (cb != null) {
            cb.accept(message);
        }
    }
}

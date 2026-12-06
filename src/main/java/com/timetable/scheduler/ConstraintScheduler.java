package com.timetable.scheduler;

import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Slot;
import com.timetable.model.Subject;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Availability-Based Constraint Scheduler:
 * 1. Step 3 feasibility check (checkAvailability) compares required periods vs teacher
 *    availability grids and class teaching slots.
 * 2. Places every class's subjects ONLY in slots where the assigned teacher IS available.
 * 3. Hard rules: no teacher clash, no class clash, exact periods/week, 2-consecutive labs
 *    never spanning break/lunch, <= 2 periods/day per subject per class, maxPeriodsPerDay respected.
 * 4. Soft rules: KEY subjects placed in earlier morning periods; subjects spread across the week.
 * 5. Backtracking with step limit + heuristic fallback with retry limit & 1-hop swap repair.
 */
public class ConstraintScheduler {
    private static final int MAX_BACKTRACK_STEPS = 200_000;
    private static final int MAX_HEURISTIC_RETRIES = 60;

    private static class PlacementTask {
        final int classIdx;
        final ClassSection cls;
        final Subject subject;
        final int teacherIdx;
        final Teacher teacher;
        final int blockSize;
        final int priority;
        final boolean consecutiveLabBlock;

        PlacementTask(int classIdx, ClassSection cls, Subject subject, int teacherIdx,
                      Teacher teacher, int blockSize, int priority, boolean consecutiveLabBlock) {
            this.classIdx = classIdx;
            this.cls = cls;
            this.subject = subject;
            this.teacherIdx = teacherIdx;
            this.teacher = teacher;
            this.blockSize = blockSize;
            this.priority = priority;
            this.consecutiveLabBlock = consecutiveLabBlock;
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
        final int numClasses;
        final int numTeachers;
        final int days;
        final int periods;
        final TimetableConfig config;
        final ClassSection[] classes;
        final Teacher[] teachers;

        final boolean[][][] classBusy;
        final boolean[][][] teacherBusy;
        final int[][] teacherDayLoad;
        final int[][] classDayLoad;
        final Map<String, int[]> classSubjDayCount = new HashMap<>();

        final PlacementTask[] tasks;
        final int[] assignedDay;
        final int[] assignedPeriod;
        int steps = 0;
        boolean stepLimitReached = false;

        SolverState(DataStore store, List<PlacementTask> taskList) {
            this.config = store.getConfig();
            this.days = config.getWorkingDays();
            this.periods = config.getPeriodsPerDay();
            this.classes = store.getClassesArray();
            this.teachers = store.getTeachersArray();
            this.numClasses = classes.length;
            this.numTeachers = teachers.length;

            this.classBusy = new boolean[numClasses][days][periods];
            this.teacherBusy = new boolean[numTeachers][days][periods];
            this.teacherDayLoad = new int[numTeachers][days];
            this.classDayLoad = new int[numClasses][days];

            for (int c = 0; c < numClasses; c++) {
                for (int d = 0; d < days; d++) {
                    for (int p = 0; p < periods; p++) {
                        if (config.isBreakOrLunch(p)) {
                            classBusy[c][d][p] = true;
                        }
                    }
                }
            }

            this.tasks = taskList.toArray(new PlacementTask[0]);
            this.assignedDay = new int[tasks.length];
            this.assignedPeriod = new int[tasks.length];
            for (int i = 0; i < tasks.length; i++) {
                assignedDay[i] = -1;
                assignedPeriod[i] = -1;
            }
        }
    }

    /**
     * Step 3: Automatic Availability & Feasibility Check.
     */
    public AvailabilityReport checkAvailability(DataStore store) {
        AvailabilityReport report = new AvailabilityReport();
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        int teachingPerDay = config.getTeachingPeriodsPerDay();
        int classCapacity = teachingPerDay * days;

        int consecutivePairsPerDay = 0;
        for (int p = 0; p < periods - 1; p++) {
            if (!config.isBreakOrLunch(p) && !config.isBreakOrLunch(p + 1)) {
                consecutivePairsPerDay++;
            }
        }
        int totalLabPairsInWeek = consecutivePairsPerDay * days;

        // OOP CONCEPT: Wrapper class Map<String, Integer> with autoboxing
        Map<String, Integer> teacherDemand = new HashMap<>();
        for (Teacher t : store.getTeachersArray()) {
            teacherDemand.put(t.getId(), 0);
        }

        for (ClassSection cls : store.getClassesArray()) {
            int reqPeriods = 0;
            int labBlocksNeeded = 0;
            List<String> classIssues = new ArrayList<>();

            for (Map.Entry<String, String> entry : cls.getSubjectTeacherMap().entrySet()) {
                String code = entry.getKey();
                String tid = entry.getValue();
                Subject sub = store.findSubjectByCode(code);
                if (sub == null) {
                    classIssues.add("Unknown subject " + code);
                    continue;
                }
                int req = cls.getRequiredPeriods(sub);
                reqPeriods += req;
                if (sub.getBlockSize() == 2) {
                    labBlocksNeeded += req / 2;
                }

                if (tid == null || tid.isBlank()) {
                    String subjLabel = store.formatSubjectDisplay(code);
                    String msg = cls.getStandardLabel() + " -> " + subjLabel + ": No teacher assigned.";
                    classIssues.add(subjLabel + " unassigned");
                    report.warnings.add(msg);
                } else {
                    Teacher t = store.findTeacherById(tid);
                    if (t == null) {
                        String subjLabel = store.formatSubjectDisplay(code);
                        classIssues.add("Missing teacher " + tid);
                        report.warnings.add(cls.getStandardLabel() + " -> " + subjLabel + ": Teacher " + tid + " does not exist.");
                    } else {
                        int prev = teacherDemand.getOrDefault(t.getId(), 0);
                        teacherDemand.put(t.getId(), prev + req);
                    }
                }
            }

            boolean ok = true;
            String msg;
            if (reqPeriods > classCapacity) {
                ok = false;
                msg = "Class " + cls.getStandardLabel() + " needs " + reqPeriods
                        + " periods but only " + classCapacity + " teaching slots exist.";
                report.warnings.add(msg);
            } else if (labBlocksNeeded > totalLabPairsInWeek) {
                ok = false;
                msg = "Class " + cls.getStandardLabel() + " needs " + labBlocksNeeded
                        + " lab blocks but only " + totalLabPairsInWeek + " consecutive slot pairs exist.";
                report.warnings.add(msg);
            } else if (!classIssues.isEmpty()) {
                ok = false;
                msg = String.join("; ", classIssues);
            } else {
                msg = "OK (" + reqPeriods + " / " + classCapacity + " slots)";
            }

            report.classRows.add(new AvailabilityReport.ClassFeasibilityRow(
                    cls.getId(), cls.getStandardLabel(), cls.getLevel().getDisplayName(),
                    reqPeriods, classCapacity, labBlocksNeeded, totalLabPairsInWeek, ok, msg
            ));
        }

        for (Teacher t : store.getTeachersArray()) {
            Integer reqObj = teacherDemand.getOrDefault(t.getId(), 0);
            int required = reqObj.intValue(); // explicit unboxing
            int rawAvail = t.countAvailableTeachingSlots(config);
            int effectiveCap = t.countEffectiveWeeklyCapacity(config);
            report.teacherRequiredMap.put(t.getId(), required);

            boolean ok = required <= effectiveCap;
            String msg;
            if (!ok) {
                if (required > rawAvail) {
                    msg = "Teacher " + t.getName() + " (" + t.getId() + ") needs " + required
                            + " periods but is available for only " + rawAvail
                            + ". Free more slots or reassign a subject.";
                } else {
                    msg = "Teacher " + t.getName() + " (" + t.getId() + ") needs " + required
                            + " periods but effective capacity is only " + effectiveCap
                            + " (max " + t.getMaxPeriodsPerDay() + "/day). Raise max/day, free slots, or reassign.";
                }
                report.warnings.add(msg);
            } else {
                msg = "OK (" + required + " req / " + effectiveCap + " cap, " + rawAvail + " avail)";
            }

            List<String> subjLabels = new ArrayList<>();
            for (String code : t.getTeachableSubjectsArray()) {
                subjLabels.add(store.formatSubjectDisplay(code));
            }
            report.teacherRows.add(new AvailabilityReport.TeacherFeasibilityRow(
                    t.getId(), t.getName(), String.join(", ", subjLabels),
                    required, rawAvail, effectiveCap, ok, msg
            ));
        }

        return report;
    }

    public GenerationResult generate(DataStore store, Consumer<String> progressCallback) {
        long startTime = System.currentTimeMillis();
        GenerationResult result = new GenerationResult();

        TimetableConfig config = store.getConfig();
        ClassSection[] classes = store.getClassesArray();
        Teacher[] teachers = store.getTeachersArray();

        if (classes.length == 0) {
            result.setSuccess(false);
            result.getUnmetConstraints().add("No classes configured. Add classes in Step 2 first.");
            result.setSummaryMessage("No classes available to schedule.");
            return result;
        }

        for (ClassSection cls : classes) {
            cls.initEmptyGrid(config.getWorkingDays(), config.getPeriodsPerDay(),
                    config.getBreakPeriodIndex(), config.getLunchPeriodIndex());
        }

        notify(progressCallback, "Checking teacher availability & capacity...");
        AvailabilityReport availReport = checkAvailability(store);
        result.getUnmetConstraints().addAll(availReport.warnings);

        Map<String, Integer> teacherIndexMap = new HashMap<>();
        for (int i = 0; i < teachers.length; i++) {
            teacherIndexMap.put(teachers[i].getId().toUpperCase(), i);
        }

        List<PlacementTask> tasks = new ArrayList<>();
        int totalRequestedUnits = 0;

        for (int cIdx = 0; cIdx < classes.length; cIdx++) {
            ClassSection cls = classes[cIdx];
            for (Map.Entry<String, String> entry : cls.getSubjectTeacherMap().entrySet()) {
                String code = entry.getKey();
                String tid = entry.getValue();
                Subject sub = store.findSubjectByCode(code);
                if (sub == null || tid == null || tid.isBlank()) {
                    continue;
                }
                Integer tIdx = teacherIndexMap.get(tid.trim().toUpperCase());
                if (tIdx == null) {
                    continue;
                }
                Teacher teacher = teachers[tIdx];
                int periodsPerWeek = cls.getRequiredPeriods(sub);
                int blockSize = Math.max(1, sub.getBlockSize());
                int numBlocks = (int) Math.ceil((double) periodsPerWeek / blockSize);

                for (int u = 0; u < numBlocks; u++) {
                    int thisBlock = (u == numBlocks - 1 && periodsPerWeek % blockSize != 0)
                            ? (periodsPerWeek % blockSize)
                            : blockSize;
                    boolean consecutiveLab = (blockSize == 2 && thisBlock == 2);
                    tasks.add(new PlacementTask(cIdx, cls, sub, tIdx, teacher,
                            thisBlock, sub.getPriority(), consecutiveLab));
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

        // MRV: sort by teacher tightness (fewest available slots relative to demand), then priority & blockSize
        Map<Integer, Integer> teacherDemand = new HashMap<>();
        Map<Integer, Integer> teacherAvail = new HashMap<>();
        for (PlacementTask task : tasks) {
            teacherDemand.put(task.teacherIdx, teacherDemand.getOrDefault(task.teacherIdx, 0) + task.blockSize);
            teacherAvail.computeIfAbsent(task.teacherIdx, idx -> teachers[idx].countAvailableTeachingSlots(config));
        }

        tasks.sort(Comparator
                .comparingInt((PlacementTask t) -> -t.priority)
                .thenComparingInt(t -> -t.blockSize)
                .thenComparingInt(t -> teacherAvail.getOrDefault(t.teacherIdx, 36) - teacherDemand.getOrDefault(t.teacherIdx, 0))
                .thenComparingInt(t -> -teacherDemand.getOrDefault(t.teacherIdx, 0))
                .thenComparing(t -> t.cls.getId())
                .thenComparing(t -> t.subject.getCode()));

        notify(progressCallback, "Running availability-based backtracking solver for " + tasks.size() + " lesson blocks...");
        SolverState backtrackState = new SolverState(store, tasks);
        boolean solvedAll = availReport.isAllPassed() && backtrack(backtrackState, 0);

        SolverState winningState = backtrackState;
        boolean usedFallback = false;

        if (!solvedAll) {
            usedFallback = true;
            notify(progressCallback, "Running heuristic solver with retry limit (" + MAX_HEURISTIC_RETRIES + " retries)...");
            winningState = runHeuristicFallback(store, tasks, progressCallback);
        }

        int placedCount = 0;
        List<PlacementTask> unplacedTasks = new ArrayList<>();
        for (int i = 0; i < winningState.tasks.length; i++) {
            PlacementTask task = winningState.tasks[i];
            int d = winningState.assignedDay[i];
            int p = winningState.assignedPeriod[i];
            if (d >= 0 && p >= 0) {
                applyTaskToGrid(task, d, p, config);
                placedCount++;
            } else {
                unplacedTasks.add(task);
            }
        }

        for (PlacementTask unplaced : unplacedTasks) {
            String reasonAndFix = diagnoseFailure(winningState, unplaced);
            String msg = unplaced.cls.getStandardLabel() + " - "
                    + unplaced.subject.getName() + " (Teacher: " + unplaced.teacher.getName()
                    + ", block " + unplaced.blockSize + "): " + reasonAndFix;
            if (!result.getUnmetConstraints().contains(msg)) {
                result.getUnmetConstraints().add(msg);
            }
        }

        for (int i = 0; i < winningState.tasks.length; i++) {
            PlacementTask task = winningState.tasks[i];
            int p = winningState.assignedPeriod[i];
            if (p >= 0 && task.subject.isKeySubject() && p > config.getMorningPeriodCutoff()) {
                result.getWarnings().add(task.cls.getStandardLabel() + " " + task.subject.getName()
                        + " (KEY) placed in afternoon at " + config.getPeriodHeader(p)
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
            result.setSummaryMessage("Completed via " + modeLabel + " with "
                    + placedCount + "/" + totalRequestedUnits + " blocks placed; "
                    + result.getUnmetConstraints().size() + " issue(s) found.");
        }
        notify(progressCallback, result.getSummaryMessage());
        return result;
    }

    private boolean backtrack(SolverState state, int idx) {
        if (idx == state.tasks.length) {
            return true;
        }
        state.steps++;
        if (state.steps > MAX_BACKTRACK_STEPS) {
            state.stepLimitReached = true;
            return false;
        }

        PlacementTask task = state.tasks[idx];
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

            for (int i = 0; i < state.tasks.length; i++) {
                PlacementTask task = state.tasks[i];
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

            for (int uIdx : unplaced) {
                if (trySingleSwapRepair(state, uIdx)) {
                    placed++;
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

    private boolean trySingleSwapRepair(SolverState state, int uIdx) {
        PlacementTask target = state.tasks[uIdx];
        if (target.blockSize != 1) {
            return false;
        }
        String key = target.classIdx + ":" + target.subject.getCode();

        for (int d = 0; d < state.days; d++) {
            int subjCount = state.classSubjDayCount.getOrDefault(key, new int[state.days])[d];
            if (subjCount + 1 > 2) {
                continue;
            }
            if (state.teacherDayLoad[target.teacherIdx][d] + 1 > target.teacher.getMaxPeriodsPerDay()) {
                continue;
            }
            for (int p = 0; p < state.periods; p++) {
                if (state.config.isBreakOrLunch(p) || !target.teacher.isAvailable(d, p)) {
                    continue;
                }
                int blockerIdx = findSingleBlocker(state, target, d, p);
                if (blockerIdx >= 0) {
                    PlacementTask blocker = state.tasks[blockerIdx];
                    int bd = state.assignedDay[blockerIdx];
                    int bp = state.assignedPeriod[blockerIdx];
                    if (blocker.blockSize == 1) {
                        removeTaskFromState(state, blockerIdx, blocker, bd, bp);
                        if (canPlaceBlock(state, target, d, p)) {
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

    private int findSingleBlocker(SolverState state, PlacementTask target, int d, int p) {
        int found = -1;
        for (int i = 0; i < state.tasks.length; i++) {
            int ad = state.assignedDay[i];
            int ap = state.assignedPeriod[i];
            if (ad != d || ap < 0) {
                continue;
            }
            PlacementTask other = state.tasks[i];
            if (p < ap || p >= ap + other.blockSize) {
                continue;
            }
            if (other.classIdx == target.classIdx || other.teacherIdx == target.teacherIdx) {
                if (found >= 0) {
                    return -1;
                }
                found = i;
            }
        }
        return found;
    }

    private List<Candidate> generateCandidates(SolverState state, PlacementTask task, Random rng, int jitter) {
        List<Candidate> candidates = new ArrayList<>();
        String key = task.classIdx + ":" + task.subject.getCode();

        for (int d = 0; d < state.days; d++) {
            int subjCount = state.classSubjDayCount.getOrDefault(key, new int[state.days])[d];
            if (subjCount + task.blockSize > 2) {
                continue;
            }
            if (state.teacherDayLoad[task.teacherIdx][d] + task.blockSize > task.teacher.getMaxPeriodsPerDay()) {
                continue;
            }

            for (int p = 0; p <= state.periods - task.blockSize; p++) {
                if (!canPlaceBlock(state, task, d, p)) {
                    continue;
                }
                int score = scorePlacement(state, task, d, p, subjCount);
                if (rng != null && jitter > 0) {
                    score += rng.nextInt(jitter * 2 + 1) - jitter;
                }
                candidates.add(new Candidate(d, p, score));
            }
        }

        candidates.sort((c1, c2) -> Integer.compare(c2.score, c1.score));
        return candidates;
    }

    private boolean canPlaceBlock(SolverState state, PlacementTask task, int d, int p) {
        for (int offset = 0; offset < task.blockSize; offset++) {
            int slotP = p + offset;
            if (state.config.isBreakOrLunch(slotP)) {
                return false;
            }
            if (!task.teacher.isAvailable(d, slotP)) {
                return false;
            }
            if (state.classBusy[task.classIdx][d][slotP] || state.teacherBusy[task.teacherIdx][d][slotP]) {
                return false;
            }
        }
        return true;
    }

    private int scorePlacement(SolverState state, PlacementTask task, int d, int p, int existingOnDay) {
        int score = 0;
        boolean inMorning = (p + task.blockSize - 1) <= state.config.getMorningPeriodCutoff();

        if (task.subject.isKeySubject()) {
            score += inMorning ? 75 : -30;
            score += Math.max(0, 20 - p * 4);
        } else if (task.blockSize == 2) {
            score += inMorning ? 10 : 18;
        } else {
            score += inMorning ? 8 : 12;
        }

        if (existingOnDay == 0) {
            score += 55;
        } else if (existingOnDay == 1) {
            score += 4;
        } else {
            score -= 40;
        }

        score -= state.classDayLoad[task.classIdx][d] * 4;
        score -= state.teacherDayLoad[task.teacherIdx][d] * 3;
        return score;
    }

    private void placeTaskInState(SolverState state, int taskIdx, PlacementTask task, int d, int p) {
        state.assignedDay[taskIdx] = d;
        state.assignedPeriod[taskIdx] = p;
        String key = task.classIdx + ":" + task.subject.getCode();
        for (int offset = 0; offset < task.blockSize; offset++) {
            int slotP = p + offset;
            state.classBusy[task.classIdx][d][slotP] = true;
            state.teacherBusy[task.teacherIdx][d][slotP] = true;
        }
        state.teacherDayLoad[task.teacherIdx][d] += task.blockSize;
        state.classDayLoad[task.classIdx][d] += task.blockSize;
        state.classSubjDayCount.computeIfAbsent(key, k -> new int[state.days])[d] += task.blockSize;
    }

    private void removeTaskFromState(SolverState state, int taskIdx, PlacementTask task, int d, int p) {
        state.assignedDay[taskIdx] = -1;
        state.assignedPeriod[taskIdx] = -1;
        String key = task.classIdx + ":" + task.subject.getCode();
        for (int offset = 0; offset < task.blockSize; offset++) {
            int slotP = p + offset;
            state.classBusy[task.classIdx][d][slotP] = false;
            state.teacherBusy[task.teacherIdx][d][slotP] = false;
        }
        state.teacherDayLoad[task.teacherIdx][d] -= task.blockSize;
        state.classDayLoad[task.classIdx][d] -= task.blockSize;
        state.classSubjDayCount.get(key)[d] -= task.blockSize;
    }

    private void applyTaskToGrid(PlacementTask task, int d, int p, TimetableConfig config) {
        Day day = Day.activeDays(config.getWorkingDays())[d];
        for (int offset = 0; offset < task.blockSize; offset++) {
            int slotP = p + offset;
            Slot slot = new Slot(day, slotP, task.cls.getId(), Slot.SlotKind.REGULAR);
            slot.setSubjectCode(task.subject.getCode());
            slot.setSubjectName(task.subject.getName());
            slot.setSubjectType(task.subject.getType());
            slot.setTeacherId(task.teacher.getId());
            slot.setTeacherName(task.teacher.getName());
            slot.setLabPart(task.consecutiveLabBlock ? (offset + 1) : 0);
            task.cls.getTimetableGrid()[d][slotP] = slot;
        }
    }

    private String diagnoseFailure(SolverState state, PlacementTask task) {
        int teacherAvailOpen = 0;
        int overlapOpen = 0;
        for (int d = 0; d < state.days; d++) {
            boolean capOk = state.teacherDayLoad[task.teacherIdx][d] + task.blockSize <= task.teacher.getMaxPeriodsPerDay();
            for (int p = 0; p <= state.periods - task.blockSize; p++) {
                boolean tAvail = true;
                boolean bothFree = capOk;
                for (int off = 0; off < task.blockSize; off++) {
                    int sp = p + off;
                    if (state.config.isBreakOrLunch(sp) || !task.teacher.isAvailable(d, sp)) {
                        tAvail = false;
                        bothFree = false;
                        break;
                    }
                    if (state.teacherBusy[task.teacherIdx][d][sp] || state.classBusy[task.classIdx][d][sp]) {
                        bothFree = false;
                    }
                }
                if (tAvail) {
                    teacherAvailOpen++;
                }
                if (bothFree) {
                    overlapOpen++;
                }
            }
        }
        if (teacherAvailOpen == 0) {
            return "Teacher " + task.teacher.getName() + " has no available slot"
                    + (task.blockSize == 2 ? " pair for a 2-period lab" : "")
                    + ". Fix: Mark more slots available in Step 1 or reassign subject in Step 2.";
        }
        if (overlapOpen == 0) {
            return "Teacher is not free at any open slot of " + task.cls.getStandardLabel()
                    + ". Fix: Free additional slots for " + task.teacher.getName() + " or reassign a subject.";
        }
        return "Max-2-per-day constraint or cross-class bottleneck. Fix: Free 1-2 extra slots for "
                + task.teacher.getName() + ".";
    }

    private void notify(Consumer<String> cb, String message) {
        if (cb != null) {
            cb.accept(message);
        }
    }
}

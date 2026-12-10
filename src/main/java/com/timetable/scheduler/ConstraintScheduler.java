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

        // MRV: sort by teacher tightness and class unavailability constraints, then priority & blockSize
        Map<Integer, Integer> teacherDemand = new HashMap<>();
        Map<Integer, Integer> teacherAvail = new HashMap<>();
        for (PlacementTask task : tasks) {
            teacherDemand.put(task.teacherIdx, teacherDemand.getOrDefault(task.teacherIdx, 0) + task.blockSize);
            teacherAvail.computeIfAbsent(task.teacherIdx, idx -> teachers[idx].countAvailableTeachingSlots(config));
        }

        Map<Integer, Integer> classConstrainedScore = new HashMap<>();
        int totalTeachingSlots = config.getWorkingDays() * config.getTeachingPeriodsPerDay();
        for (PlacementTask task : tasks) {
            int unavail = totalTeachingSlots - teacherAvail.getOrDefault(task.teacherIdx, totalTeachingSlots);
            classConstrainedScore.merge(task.classIdx, unavail, Integer::sum);
        }

        // Compute tightest single-slot teacher availability per class (fewest available teachers in any P1..P4 slot)
        int[] classTightestSlotTeachers = new int[classes.length];
        for (int cIdx = 0; cIdx < classes.length; cIdx++) {
            ClassSection cls = classes[cIdx];
            int minTeachers = Integer.MAX_VALUE;
            for (int d = 0; d < config.getWorkingDays(); d++) {
                for (int p = 0; p < config.getPeriodsPerDay(); p++) {
                    if (config.isBreakOrLunch(p)) {
                        continue;
                    }
                    java.util.Set<String> availHere = new java.util.HashSet<>();
                    for (String tid : cls.getSubjectTeacherMap().values()) {
                        Teacher t = tid != null ? store.findTeacherById(tid) : null;
                        if (t != null && t.isAvailable(d, p)) {
                            availHere.add(t.getId());
                        }
                    }
                    if (availHere.size() < minTeachers) {
                        minTeachers = availHere.size();
                    }
                }
            }
            classTightestSlotTeachers[cIdx] = minTeachers == Integer.MAX_VALUE ? 99 : minTeachers;
        }

        int[] teacherClassCount = new int[teachers.length];
        for (int cIdx = 0; cIdx < classes.length; cIdx++) {
            java.util.Set<String> seenT = new java.util.HashSet<>(classes[cIdx].getSubjectTeacherMap().values());
            for (String tid : seenT) {
                Integer idx = tid != null ? teacherIndexMap.get(tid.trim().toUpperCase()) : null;
                if (idx != null) {
                    teacherClassCount[idx]++;
                }
            }
        }

        tasks.sort(Comparator
                .comparingInt((PlacementTask t) -> -t.priority)
                .thenComparingInt(t -> -t.blockSize)
                .thenComparingInt(t -> teacherAvail.getOrDefault(t.teacherIdx, 36) - teacherDemand.getOrDefault(t.teacherIdx, 0))
                .thenComparingInt(t -> classTightestSlotTeachers[t.classIdx])
                .thenComparingInt(t -> teacherClassCount[t.teacherIdx])
                .thenComparingInt(t -> -classConstrainedScore.getOrDefault(t.classIdx, 0))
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

        compactFreePeriodsToEnd(winningState);
        repairRemainingGapsWithMiniBacktrack(winningState);
        compactFreePeriodsToEnd(winningState);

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

        int gapsBefore = 0;
        for (int sp = 0; sp < p; sp++) {
            if (!state.config.isBreakOrLunch(sp) && !state.classBusy[task.classIdx][d][sp]) {
                gapsBefore++;
            }
        }

        // Strongly prefer earlier periods across all subjects so FREE slots stay at the end of the day
        score += (state.periods - p) * 28;
        score -= gapsBefore * 65;

        if (task.subject.isKeySubject()) {
            score += inMorning ? 85 : -40;
        } else if (task.blockSize == 2) {
            score += inMorning ? 20 : 0;
        } else {
            score += inMorning ? 15 : 0;
        }

        // Least-Constraining-Value: avoid tying up a teacher at (d, p) when another class has few teachers free there
        int otherTightClassesBlocked = countTightClassesNeedingTeacherAt(state, task, d, p);
        score -= otherTightClassesBlocked * 18;

        if (existingOnDay == 0) {
            score += 55;
        } else if (existingOnDay == 1) {
            score += 4;
        } else {
            score -= 40;
        }

        score -= state.classDayLoad[task.classIdx][d] * 14;
        score -= state.teacherDayLoad[task.teacherIdx][d] * 3;
        return score;
    }

    private int countTightClassesNeedingTeacherAt(SolverState state, PlacementTask task, int d, int p) {
        boolean[] seen = new boolean[state.classBusy.length];
        int count = 0;
        for (int off = 0; off < task.blockSize; off++) {
            int sp = p + off;
            for (int i = 0; i < state.tasks.length; i++) {
                PlacementTask other = state.tasks[i];
                if (state.assignedDay[i] >= 0 || other.classIdx == task.classIdx || seen[other.classIdx]) {
                    continue;
                }
                if (other.teacherIdx == task.teacherIdx && !state.classBusy[other.classIdx][d][sp]
                        && other.teacher.isAvailable(d, sp)) {
                    seen[other.classIdx] = true;
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * Compacts each class's daily schedule toward earlier periods while preserving all hard constraints
     * (teacher availability, zero clashes, consecutive labs, max/day, <=2/day), pushing all FREE slots
     * to the end of the day.
     */
    private void compactFreePeriodsToEnd(SolverState state) {
        if (state == null || state.tasks.length == 0) {
            return;
        }
        int numClasses = state.classBusy.length;
        for (int pass = 0; pass < 24; pass++) {
            boolean anyChange = false;
            for (int c = 0; c < numClasses; c++) {
                for (int d = 0; d < state.days; d++) {
                    if (compactClassDay(state, c, d)) {
                        anyChange = true;
                    }
                }
            }
            if (!anyChange) {
                break;
            }
        }
    }

    private boolean compactClassDay(SolverState state, int classIdx, int d) {
        boolean changedAny = false;
        while (true) {
            int pLast = lastOccupiedTeachingSlot(state, classIdx, d);
            if (pLast < 0) {
                break;
            }
            int pEmpty = firstEmptyTeachingSlotBefore(state, classIdx, d, pLast);
            if (pEmpty < 0) {
                break;
            }

            int lastIdx = findTaskAt(state, classIdx, d, pLast);
            if (lastIdx < 0) {
                break;
            }
            PlacementTask lastTask = state.tasks[lastIdx];
            int lastStart = state.assignedPeriod[lastIdx];

            boolean moved = false;

            // Strategy 1: Move the trailing block directly earlier on the same day
            if (lastTask.blockSize == 1) {
                removeTaskFromState(state, lastIdx, lastTask, d, lastStart);
                if (canPlaceBlock(state, lastTask, d, pEmpty)) {
                    placeTaskInState(state, lastIdx, lastTask, d, pEmpty);
                    moved = true;
                } else {
                    placeTaskInState(state, lastIdx, lastTask, d, lastStart);
                }
            } else if (lastTask.blockSize == 2) {
                moved = tryShiftLabEarlierOnDay(state, classIdx, d, lastIdx, lastStart);
            }

            // Strategy 1b: Pull any single-period task on day d directly into pEmpty (reduces total gaps/indices)
            if (!moved) {
                moved = tryPullEarlierTaskIntoEmpty(state, classIdx, d, pEmpty, pLast);
            }

            // Strategy 2: Same-day swap with an earlier 1-period task that can move into pEmpty
            if (!moved && lastTask.blockSize == 1) {
                moved = trySameDayRotateIntoEmpty(state, classIdx, d, pEmpty, lastIdx, lastStart);
            }

            // Strategy 3: Move trailing task to another day's contiguous slot (without adding gaps)
            if (!moved) {
                moved = tryMoveTrailingToAnotherDay(state, classIdx, d, lastIdx, lastStart);
            }

            // Strategy 4: Cross-day swap so another day's single period fills pEmpty on day d
            if (!moved && lastTask.blockSize == 1) {
                moved = tryCrossDaySwapIntoEmpty(state, classIdx, d, pEmpty, lastIdx, lastStart);
            }

            // Strategy 5: Cross-class teacher swap at (d, pEmpty) so a teacher of day d becomes free at pEmpty
            if (!moved) {
                moved = tryCrossClassFreeTeacherIntoEmpty(state, classIdx, d, pEmpty, lastIdx, lastStart);
            }

            if (!moved) {
                break;
            }
            changedAny = true;
        }
        return changedAny;
    }

    private boolean tryCrossClassFreeTeacherIntoEmpty(SolverState state, int classIdx, int d,
                                                      int pEmpty, int lastIdx, int lastStart) {
        PlacementTask lastTask = state.tasks[lastIdx];
        List<Integer> candList = new ArrayList<>();
        // 1. Same-day 1-period tasks after pEmpty
        for (int pCand = pEmpty + 1; pCand <= lastStart; pCand++) {
            int candIdx = findTaskAt(state, classIdx, d, pCand);
            if (candIdx >= 0 && state.tasks[candIdx].blockSize == 1 && !candList.contains(candIdx)) {
                candList.add(candIdx);
            }
        }
        // 2. Trailing 1-period tasks from other days (respecting daily limits when pulled to day d)
        for (int d2 = 0; d2 < state.days; d2++) {
            if (d2 == d) {
                continue;
            }
            int d2Last = lastOccupiedTeachingSlot(state, classIdx, d2);
            if (d2Last >= 0) {
                int candIdx = findTaskAt(state, classIdx, d2, d2Last);
                if (candIdx >= 0 && state.tasks[candIdx].blockSize == 1 && !candList.contains(candIdx)) {
                    candList.add(candIdx);
                }
            }
        }

        for (int candIdx : candList) {
            int candDay = state.assignedDay[candIdx];
            int pCand = state.assignedPeriod[candIdx];
            PlacementTask candTask = state.tasks[candIdx];
            if (!candTask.teacher.isAvailable(d, pEmpty) || !state.teacherBusy[candTask.teacherIdx][d][pEmpty]) {
                continue;
            }
            if (candDay != d) {
                String cKey = classIdx + ":" + candTask.subject.getCode();
                if (state.classSubjDayCount.getOrDefault(cKey, new int[state.days])[d] + 1 > 2) {
                    continue;
                }
                if (state.teacherDayLoad[candTask.teacherIdx][d] + 1 > candTask.teacher.getMaxPeriodsPerDay()) {
                    continue;
                }
            }
            int blockerIdx = findTeacherTaskAt(state, candTask.teacherIdx, d, pEmpty);
            if (blockerIdx < 0 || state.tasks[blockerIdx].blockSize != 1) {
                continue;
            }
            PlacementTask blockerTask = state.tasks[blockerIdx];
            int otherClass = blockerTask.classIdx;

            // Try swapping blockerTask in otherClass with another single-period slot on the same day d in otherClass
            for (int pOther = 0; pOther < state.periods; pOther++) {
                if (pOther == pEmpty) {
                    continue;
                }
                int otherSwapIdx = findTaskAt(state, otherClass, d, pOther);
                if (otherSwapIdx < 0 || otherSwapIdx == blockerIdx || state.tasks[otherSwapIdx].blockSize != 1) {
                    continue;
                }
                PlacementTask otherSwapTask = state.tasks[otherSwapIdx];
                if (!otherSwapTask.teacher.isAvailable(d, pEmpty) || state.teacherBusy[otherSwapTask.teacherIdx][d][pEmpty]) {
                    continue;
                }
                if (!blockerTask.teacher.isAvailable(d, pOther) || state.teacherBusy[blockerTask.teacherIdx][d][pOther]) {
                    continue;
                }

                removeTaskFromState(state, blockerIdx, blockerTask, d, pEmpty);
                removeTaskFromState(state, otherSwapIdx, otherSwapTask, d, pOther);
                placeTaskInState(state, otherSwapIdx, otherSwapTask, d, pEmpty);
                placeTaskInState(state, blockerIdx, blockerTask, d, pOther);

                if (tryApplyCandMove(state, d, pEmpty, lastIdx, lastStart, candIdx, candDay, pCand)) {
                    return true;
                }

                removeTaskFromState(state, otherSwapIdx, otherSwapTask, d, pEmpty);
                removeTaskFromState(state, blockerIdx, blockerTask, d, pOther);
                placeTaskInState(state, blockerIdx, blockerTask, d, pEmpty);
                placeTaskInState(state, otherSwapIdx, otherSwapTask, d, pOther);
            }

            // Fallback: swap blockerTask at (d, pEmpty) with another single-period task on ANY day d2 of otherClass
            for (int d2 = 0; d2 < state.days; d2++) {
                if (d2 == d) {
                    continue;
                }
                for (int pOther = 0; pOther < state.periods; pOther++) {
                    int otherSwapIdx = findTaskAt(state, otherClass, d2, pOther);
                    if (otherSwapIdx < 0 || state.tasks[otherSwapIdx].blockSize != 1) {
                        continue;
                    }
                    PlacementTask otherSwapTask = state.tasks[otherSwapIdx];
                    if (!otherSwapTask.teacher.isAvailable(d, pEmpty) || state.teacherBusy[otherSwapTask.teacherIdx][d][pEmpty]) {
                        continue;
                    }
                    if (!blockerTask.teacher.isAvailable(d2, pOther) || state.teacherBusy[blockerTask.teacherIdx][d2][pOther]) {
                        continue;
                    }
                    boolean sameSubj = blockerTask.subject.getCode().equals(otherSwapTask.subject.getCode());
                    if (!sameSubj) {
                        int bOnD2 = state.classSubjDayCount.getOrDefault(otherClass + ":" + blockerTask.subject.getCode(), new int[state.days])[d2];
                        int oOnD = state.classSubjDayCount.getOrDefault(otherClass + ":" + otherSwapTask.subject.getCode(), new int[state.days])[d];
                        if (bOnD2 + 1 > 2 || oOnD + 1 > 2) {
                            continue;
                        }
                    }
                    if (blockerTask.teacherIdx != otherSwapTask.teacherIdx) {
                        if (state.teacherDayLoad[blockerTask.teacherIdx][d2] + 1 > blockerTask.teacher.getMaxPeriodsPerDay()) {
                            continue;
                        }
                        if (state.teacherDayLoad[otherSwapTask.teacherIdx][d] + 1 > otherSwapTask.teacher.getMaxPeriodsPerDay()) {
                            continue;
                        }
                    }

                    removeTaskFromState(state, blockerIdx, blockerTask, d, pEmpty);
                    removeTaskFromState(state, otherSwapIdx, otherSwapTask, d2, pOther);
                    placeTaskInState(state, otherSwapIdx, otherSwapTask, d, pEmpty);
                    placeTaskInState(state, blockerIdx, blockerTask, d2, pOther);

                    if (tryApplyCandMove(state, d, pEmpty, lastIdx, lastStart, candIdx, candDay, pCand)) {
                        return true;
                    }

                    removeTaskFromState(state, otherSwapIdx, otherSwapTask, d, pEmpty);
                    removeTaskFromState(state, blockerIdx, blockerTask, d2, pOther);
                    placeTaskInState(state, blockerIdx, blockerTask, d, pEmpty);
                    placeTaskInState(state, otherSwapIdx, otherSwapTask, d2, pOther);
                }
            }
        }
        return false;
    }

    private boolean tryApplyCandMove(SolverState state, int d, int pEmpty, int lastIdx, int lastStart,
                                     int candIdx, int candDay, int pCand) {
        PlacementTask lastTask = state.tasks[lastIdx];
        PlacementTask candTask = state.tasks[candIdx];
        if (candIdx == lastIdx) {
            removeTaskFromState(state, lastIdx, lastTask, d, lastStart);
            if (canPlaceBlock(state, lastTask, d, pEmpty)) {
                placeTaskInState(state, lastIdx, lastTask, d, pEmpty);
                return true;
            }
            placeTaskInState(state, lastIdx, lastTask, d, lastStart);
            return false;
        }
        removeTaskFromState(state, candIdx, candTask, candDay, pCand);
        if (canPlaceBlock(state, candTask, d, pEmpty)) {
            placeTaskInState(state, candIdx, candTask, d, pEmpty);
            if (candDay == d && lastTask.blockSize == 1) {
                removeTaskFromState(state, lastIdx, lastTask, d, lastStart);
                if (canPlaceBlock(state, lastTask, d, pCand)) {
                    placeTaskInState(state, lastIdx, lastTask, d, pCand);
                } else {
                    placeTaskInState(state, lastIdx, lastTask, d, lastStart);
                }
            }
            return true;
        }
        placeTaskInState(state, candIdx, candTask, candDay, pCand);
        return false;
    }

    private int findTeacherTaskAt(SolverState state, int teacherIdx, int d, int slotP) {
        if (slotP < 0 || slotP >= state.periods || state.config.isBreakOrLunch(slotP) || !state.teacherBusy[teacherIdx][d][slotP]) {
            return -1;
        }
        for (int i = 0; i < state.tasks.length; i++) {
            if (state.tasks[i].teacherIdx == teacherIdx && state.assignedDay[i] == d) {
                int ap = state.assignedPeriod[i];
                if (ap >= 0 && slotP >= ap && slotP < ap + state.tasks[i].blockSize) {
                    return i;
                }
            }
        }
        return -1;
    }

    /**
     * Final targeted repair: if any (class, day) still has an internal FREE gap before its last
     * occupied period, unplace that day's tasks plus conflicting tasks at (d, pEmpty) across other classes
     * and re-solve that tiny subset while strictly requiring fewer total gaps.
     */
    private void repairRemainingGapsWithMiniBacktrack(SolverState state) {
        if (state == null || state.tasks.length == 0) {
            return;
        }
        int numClasses = state.classBusy.length;
        for (int round = 0; round < 3; round++) {
            boolean fixedAny = false;
            for (int c = 0; c < numClasses; c++) {
                for (int d = 0; d < state.days; d++) {
                    int pLast = lastOccupiedTeachingSlot(state, c, d);
                    int pEmpty = pLast >= 0 ? firstEmptyTeachingSlotBefore(state, c, d, pLast) : -1;
                    if (pEmpty < 0) {
                        continue;
                    }
                    if (repairSingleClassDayGap(state, c, d, pEmpty)) {
                        compactClassDay(state, c, d);
                        fixedAny = true;
                    }
                }
            }
            if (!fixedAny) {
                break;
            }
        }
    }

    private boolean repairSingleClassDayGap(SolverState state, int targetClass, int targetDay, int pEmpty) {
        int baselineGaps = countTotalInternalGaps(state);

        // Collect all tasks of targetClass on targetDay + tasks in other classes occupying teachers of targetClass at pEmpty (or nearby slots on targetDay)
        java.util.LinkedHashSet<Integer> affectedSet = new java.util.LinkedHashSet<>();
        java.util.Set<Integer> classTeachers = new java.util.HashSet<>();
        for (int i = 0; i < state.tasks.length; i++) {
            if (state.tasks[i].classIdx == targetClass) {
                classTeachers.add(state.tasks[i].teacherIdx);
                if (state.assignedDay[i] == targetDay) {
                    affectedSet.add(i);
                }
            }
        }
        // Also pull up to 1 additional single-period task on another day of targetClass so daily loads can rebalance cleanly
        for (int i = 0; i < state.tasks.length; i++) {
            if (state.tasks[i].classIdx == targetClass && state.assignedDay[i] != targetDay
                    && state.assignedDay[i] >= 0 && state.tasks[i].blockSize == 1) {
                int od = state.assignedDay[i];
                if (state.classDayLoad[targetClass][od] <= 2 || state.classDayLoad[targetClass][od] >= 5) {
                    affectedSet.add(i);
                }
            }
        }
        for (int i = 0; i < state.tasks.length; i++) {
            if (state.assignedDay[i] == targetDay && state.assignedPeriod[i] >= 0) {
                int ap = state.assignedPeriod[i];
                int blk = state.tasks[i].blockSize;
                if (classTeachers.contains(state.tasks[i].teacherIdx)
                        && (pEmpty >= ap && pEmpty < ap + blk || ap <= 1)) {
                    affectedSet.add(i);
                }
            }
        }
        if (affectedSet.size() > 20) {
            return false;
        }

        List<Integer> subset = new ArrayList<>(affectedSet);
        Map<Integer, int[]> savedPos = new HashMap<>();
        for (int idx : subset) {
            savedPos.put(idx, new int[]{state.assignedDay[idx], state.assignedPeriod[idx]});
            if (state.assignedDay[idx] >= 0 && state.assignedPeriod[idx] >= 0) {
                removeTaskFromState(state, idx, state.tasks[idx], state.assignedDay[idx], state.assignedPeriod[idx]);
            }
        }

        // Put targetClass tasks first so they fill pEmpty cleanly
        subset.sort((a, b) -> {
            boolean aTarget = state.tasks[a].classIdx == targetClass;
            boolean bTarget = state.tasks[b].classIdx == targetClass;
            if (aTarget != bTarget) {
                return aTarget ? -1 : 1;
            }
            return Integer.compare(-state.tasks[a].blockSize, -state.tasks[b].blockSize);
        });

        int[] steps = {0};
        boolean ok = miniBacktrack(state, subset, 0, targetClass, targetDay, baselineGaps, steps);
        if (ok && countClassDayInternalGaps(state, targetClass, targetDay) == 0 && countTotalInternalGaps(state) < baselineGaps) {
            return true;
        }

        // Restore original placement on failure
        for (int idx : subset) {
            if (state.assignedDay[idx] >= 0 && state.assignedPeriod[idx] >= 0) {
                removeTaskFromState(state, idx, state.tasks[idx], state.assignedDay[idx], state.assignedPeriod[idx]);
            }
        }
        for (Map.Entry<Integer, int[]> e : savedPos.entrySet()) {
            int idx = e.getKey();
            int sd = e.getValue()[0];
            int sp = e.getValue()[1];
            if (sd >= 0 && sp >= 0) {
                placeTaskInState(state, idx, state.tasks[idx], sd, sp);
            }
        }
        return false;
    }

    private boolean miniBacktrack(SolverState state, List<Integer> subset, int pos,
                                  int targetClass, int targetDay, int maxAllowedGaps, int[] steps) {
        if (pos == subset.size()) {
            return countClassDayInternalGaps(state, targetClass, targetDay) == 0
                    && countTotalInternalGaps(state) < maxAllowedGaps;
        }
        if (++steps[0] > 8_000) {
            return false;
        }
        int taskIdx = subset.get(pos);
        PlacementTask task = state.tasks[taskIdx];
        List<Candidate> candidates = generateCandidates(state, task, null, 0);
        int tried = 0;
        for (Candidate c : candidates) {
            if (++tried > 12) {
                break;
            }
            placeTaskInState(state, taskIdx, task, c.day, c.period);
            if (miniBacktrack(state, subset, pos + 1, targetClass, targetDay, maxAllowedGaps, steps)) {
                return true;
            }
            removeTaskFromState(state, taskIdx, task, c.day, c.period);
            if (steps[0] > 8_000) {
                return false;
            }
        }
        return false;
    }

    private int countTotalInternalGaps(SolverState state) {
        int gaps = 0;
        int numClasses = state.classBusy.length;
        for (int c = 0; c < numClasses; c++) {
            for (int d = 0; d < state.days; d++) {
                gaps += countClassDayInternalGaps(state, c, d);
            }
        }
        return gaps;
    }

    private int countClassDayInternalGaps(SolverState state, int classIdx, int d) {
        int lastOcc = lastOccupiedTeachingSlot(state, classIdx, d);
        if (lastOcc < 0) {
            return 0;
        }
        int gaps = 0;
        for (int p = 0; p < lastOcc; p++) {
            if (!state.config.isBreakOrLunch(p) && !state.classBusy[classIdx][d][p]) {
                gaps++;
            }
        }
        return gaps;
    }

    private boolean tryShiftLabEarlierOnDay(SolverState state, int classIdx, int d, int labIdx, int labStart) {
        PlacementTask labTask = state.tasks[labIdx];
        for (int pPair = 0; pPair < labStart; pPair++) {
            if (pPair + 1 >= state.periods || state.config.isBreakOrLunch(pPair) || state.config.isBreakOrLunch(pPair + 1)) {
                continue;
            }
            int occA = findTaskAt(state, classIdx, d, pPair);
            int occB = findTaskAt(state, classIdx, d, pPair + 1);
            if (occA < 0 && occB < 0) {
                removeTaskFromState(state, labIdx, labTask, d, labStart);
                if (canPlaceBlock(state, labTask, d, pPair)) {
                    placeTaskInState(state, labIdx, labTask, d, pPair);
                    return true;
                }
                placeTaskInState(state, labIdx, labTask, d, labStart);
            } else if (occA != occB && (occA < 0 || occB < 0)) {
                int blockerIdx = occA >= 0 ? occA : occB;
                int blockerStart = state.assignedPeriod[blockerIdx];
                PlacementTask blocker = state.tasks[blockerIdx];
                if (blocker.blockSize == 1) {
                    removeTaskFromState(state, labIdx, labTask, d, labStart);
                    removeTaskFromState(state, blockerIdx, blocker, d, blockerStart);
                    if (canPlaceBlock(state, labTask, d, pPair)) {
                        placeTaskInState(state, labIdx, labTask, d, pPair);
                        int targetForBlocker = canPlaceBlock(state, blocker, d, labStart) ? labStart
                                : (canPlaceBlock(state, blocker, d, labStart + 1) ? labStart + 1 : -1);
                        if (targetForBlocker >= 0) {
                            placeTaskInState(state, blockerIdx, blocker, d, targetForBlocker);
                            return true;
                        }
                        removeTaskFromState(state, labIdx, labTask, d, pPair);
                    }
                    placeTaskInState(state, blockerIdx, blocker, d, blockerStart);
                    placeTaskInState(state, labIdx, labTask, d, labStart);
                }
            }
        }
        return false;
    }

    private boolean tryPullEarlierTaskIntoEmpty(SolverState state, int classIdx, int d,
                                               int pEmpty, int pLast) {
        for (int pMid = pEmpty + 1; pMid <= pLast; pMid++) {
            int midIdx = findTaskAt(state, classIdx, d, pMid);
            if (midIdx < 0 || state.tasks[midIdx].blockSize != 1) {
                continue;
            }
            PlacementTask midTask = state.tasks[midIdx];
            removeTaskFromState(state, midIdx, midTask, d, pMid);
            if (canPlaceBlock(state, midTask, d, pEmpty)) {
                placeTaskInState(state, midIdx, midTask, d, pEmpty);
                return true;
            }
            placeTaskInState(state, midIdx, midTask, d, pMid);
        }
        return false;
    }

    private boolean trySameDayRotateIntoEmpty(SolverState state, int classIdx, int d,
                                             int pEmpty, int lastIdx, int lastStart) {
        PlacementTask lastTask = state.tasks[lastIdx];
        for (int pMid = 0; pMid < lastStart; pMid++) {
            if (state.config.isBreakOrLunch(pMid) || !state.classBusy[classIdx][d][pMid]) {
                continue;
            }
            int midIdx = findTaskAt(state, classIdx, d, pMid);
            if (midIdx < 0 || midIdx == lastIdx || state.tasks[midIdx].blockSize != 1) {
                continue;
            }
            PlacementTask midTask = state.tasks[midIdx];
            removeTaskFromState(state, lastIdx, lastTask, d, lastStart);
            removeTaskFromState(state, midIdx, midTask, d, pMid);
            if (canPlaceBlock(state, midTask, d, pEmpty)) {
                placeTaskInState(state, midIdx, midTask, d, pEmpty);
                if (canPlaceBlock(state, lastTask, d, pMid)) {
                    placeTaskInState(state, lastIdx, lastTask, d, pMid);
                    return true;
                }
                removeTaskFromState(state, midIdx, midTask, d, pEmpty);
            }
            placeTaskInState(state, midIdx, midTask, d, pMid);
            placeTaskInState(state, lastIdx, lastTask, d, lastStart);
        }
        return false;
    }

    private boolean tryMoveTrailingToAnotherDay(SolverState state, int classIdx, int d,
                                                int lastIdx, int lastStart) {
        PlacementTask task = state.tasks[lastIdx];
        String key = classIdx + ":" + task.subject.getCode();
        for (int d2 = 0; d2 < state.days; d2++) {
            if (d2 == d) {
                continue;
            }
            int subjOnD2 = state.classSubjDayCount.getOrDefault(key, new int[state.days])[d2];
            if (subjOnD2 + task.blockSize > 2) {
                continue;
            }
            if (state.teacherDayLoad[task.teacherIdx][d2] + task.blockSize > task.teacher.getMaxPeriodsPerDay()) {
                continue;
            }
            int lastOnD2 = lastOccupiedTeachingSlot(state, classIdx, d2);
            int targetStart = firstEmptyTeachingSlotBefore(state, classIdx, d2, state.periods);
            if (targetStart < 0 || (lastOnD2 >= 0 && targetStart > lastOnD2 + 2 && task.blockSize == 1)) {
                // Keep target day compact (prefer appending right after its last occupied period or filling a gap)
                int appendStart = findNextAppendSlot(state, classIdx, d2, lastOnD2);
                targetStart = appendStart;
            }
            if (targetStart < 0 || targetStart + task.blockSize > state.periods) {
                continue;
            }
            if (!wouldStayCompactAfterPlace(state, classIdx, d2, targetStart, task.blockSize)) {
                continue;
            }
            removeTaskFromState(state, lastIdx, task, d, lastStart);
            if (canPlaceBlock(state, task, d2, targetStart)) {
                placeTaskInState(state, lastIdx, task, d2, targetStart);
                return true;
            }
            placeTaskInState(state, lastIdx, task, d, lastStart);
        }
        return false;
    }

    private boolean tryCrossDaySwapIntoEmpty(SolverState state, int classIdx, int d,
                                             int pEmpty, int lastIdx, int lastStart) {
        PlacementTask lastTask = state.tasks[lastIdx];
        String lastKey = classIdx + ":" + lastTask.subject.getCode();
        for (int d2 = 0; d2 < state.days; d2++) {
            if (d2 == d) {
                continue;
            }
            for (int p2 = 0; p2 < state.periods; p2++) {
                int otherIdx = findTaskAt(state, classIdx, d2, p2);
                if (otherIdx < 0 || state.tasks[otherIdx].blockSize != 1) {
                    continue;
                }
                PlacementTask otherTask = state.tasks[otherIdx];
                String otherKey = classIdx + ":" + otherTask.subject.getCode();

                boolean sameSubj = lastTask.subject.getCode().equals(otherTask.subject.getCode());
                if (!sameSubj) {
                    int lastOnD2 = state.classSubjDayCount.getOrDefault(lastKey, new int[state.days])[d2];
                    int otherOnD = state.classSubjDayCount.getOrDefault(otherKey, new int[state.days])[d];
                    if (lastOnD2 + 1 > 2 || otherOnD + 1 > 2) {
                        continue;
                    }
                }
                boolean sameTeacher = lastTask.teacherIdx == otherTask.teacherIdx;
                if (!sameTeacher) {
                    if (state.teacherDayLoad[lastTask.teacherIdx][d2] + 1 > lastTask.teacher.getMaxPeriodsPerDay()) {
                        continue;
                    }
                    if (state.teacherDayLoad[otherTask.teacherIdx][d] + 1 > otherTask.teacher.getMaxPeriodsPerDay()) {
                        continue;
                    }
                }

                removeTaskFromState(state, lastIdx, lastTask, d, lastStart);
                removeTaskFromState(state, otherIdx, otherTask, d2, p2);
                if (canPlaceBlock(state, otherTask, d, pEmpty) && canPlaceBlock(state, lastTask, d2, p2)) {
                    placeTaskInState(state, otherIdx, otherTask, d, pEmpty);
                    placeTaskInState(state, lastIdx, lastTask, d2, p2);
                    return true;
                }
                placeTaskInState(state, otherIdx, otherTask, d2, p2);
                placeTaskInState(state, lastIdx, lastTask, d, lastStart);
            }
        }
        return false;
    }

    private int findNextAppendSlot(SolverState state, int classIdx, int d, int lastOccupied) {
        int start = Math.max(0, lastOccupied + 1);
        for (int p = start; p < state.periods; p++) {
            if (!state.config.isBreakOrLunch(p) && !state.classBusy[classIdx][d][p]) {
                return p;
            }
        }
        return -1;
    }

    private boolean wouldStayCompactAfterPlace(SolverState state, int classIdx, int d, int startP, int blockSize) {
        for (int p = 0; p < startP; p++) {
            if (!state.config.isBreakOrLunch(p) && !state.classBusy[classIdx][d][p]) {
                return false;
            }
        }
        return startP + blockSize <= state.periods;
    }

    private int lastOccupiedTeachingSlot(SolverState state, int classIdx, int d) {
        for (int p = state.periods - 1; p >= 0; p--) {
            if (!state.config.isBreakOrLunch(p) && state.classBusy[classIdx][d][p]) {
                return p;
            }
        }
        return -1;
    }

    private int firstEmptyTeachingSlotBefore(SolverState state, int classIdx, int d, int limitSlot) {
        for (int p = 0; p < limitSlot; p++) {
            if (!state.config.isBreakOrLunch(p) && !state.classBusy[classIdx][d][p]) {
                return p;
            }
        }
        return -1;
    }

    private int findTaskAt(SolverState state, int classIdx, int d, int slotP) {
        if (slotP < 0 || slotP >= state.periods || state.config.isBreakOrLunch(slotP) || !state.classBusy[classIdx][d][slotP]) {
            return -1;
        }
        for (int i = 0; i < state.tasks.length; i++) {
            if (state.tasks[i].classIdx == classIdx && state.assignedDay[i] == d) {
                int ap = state.assignedPeriod[i];
                if (ap >= 0 && slotP >= ap && slotP < ap + state.tasks[i].blockSize) {
                    return i;
                }
            }
        }
        return -1;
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

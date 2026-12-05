# Smart Timetable Generator

A plain Java (JDK 17+) Swing desktop application that automatically generates conflict-free, section-wise timetables across **High School**, **Undergraduate (UG)**, and **Postgraduate (PG)** levels.

## Features

- **Teacher Management**: Add/edit/delete teachers with department, teachable subjects, `maxPeriodsPerDay`, and a clickable 2D unavailability grid (`days x periods`).
- **Subject Management**: Manage `CORE`, `LAB`, and `ELECTIVE` subjects. Key subjects automatically receive extra weekly hours and morning priority; labs occupy 2 consecutive non-break periods; weekly hours can be adjusted live via `Adjustable`.
- **Class / Section Management**: Configure sections across `HIGH_SCHOOL`, `UG`, and `PG` and assign subjects to teachers.
- **Constraint-Based Scheduler**:
  - Sorts subjects by priority (key subjects & labs first).
  - Solves using **backtracking**, with a **heuristic fallback (with retry limit)** if constraints are tight, and reports any unmet constraints clearly.
  - Enforces no teacher clash, no section clash, teacher unavailability, daily max periods, consecutive non-break lab blocks, max 2 periods of the same subject per day, and weekly spread.
  - Configurable working days (Mon–Fri / Mon–Sat), periods per day, break/lunch slots, and morning cutoff.
- **Views & Manual Editing**:
  - Section-wise timetable, Teacher-wise timetable (across all years/levels), and Free-Slot Finder for substitutions.
  - Validated manual slot swapping with clash dialogs and a `Stack`-powered **UNDO** button.
- **Week Handling**:
  - Standard repeating weekly schedule or alternating **Week A / Week B** for rotating labs/electives.
  - Date-based **Holidays** and **1-Week Substitution Overrides** when a teacher is absent, without altering the base timetable.
- **Reports & Export**:
  - Teacher workload (total & average periods/week), unassigned subjects, and utilization summary.
  - Export to **CSV**, **Printable TXT**, and pure-Java **PDF** (plus Swing Print).
- **Persistence**: Automatically saves and loads state in `data/` (`config.json` + CSV files).

## Folder Structure

```text
Timetable/
├── src/main/java/com/timetable/
│   ├── exceptions/   # TeacherClashException, SectionClashException, OverloadedTeacherException
│   ├── model/        # Enums, Interfaces, Subject hierarchy, Teacher, Section, TimetableSlot, DataStore
│   ├── scheduler/    # ConstraintScheduler, ClashValidator, TimetableEditor (Undo Stack), GenerationThread
│   ├── util/         # PersistenceManager, WeekResolver, ReportGenerator, ExportService, SampleDataFactory
│   └── ui/           # Swing desktop UI (Main, MainFrame, TimetableWorkspacePanel, management & report panels)
├── src/test/java/com/timetable/
│   └── TimetableTests.java
├── docs/
│   └── OOP_DESIGN.md
├── compile.bat
├── run.bat
└── test.bat
```

## How to Compile, Test, and Run (JDK 17+)

### Windows (Batch Scripts)
```bat
compile.bat
test.bat
run.bat
```

### Manual `javac` / `java` Commands (Windows PowerShell)
1. **Compile application and tests**:
```powershell
mkdir out -Force
Get-ChildItem -Path src\main\java -Recurse -Filter *.java | ForEach-Object { $_.FullName } | Set-Content sources_main.txt
javac -encoding UTF-8 -d out "@sources_main.txt"
Get-ChildItem -Path src\test\java -Recurse -Filter *.java | ForEach-Object { $_.FullName } | Set-Content sources_test.txt
javac -encoding UTF-8 -cp out -d out "@sources_test.txt"
```

2. **Run unit tests**:
```powershell
java -cp out com.timetable.TimetableTests
```

3. **Run Swing Desktop Application**:
```powershell
java -cp out com.timetable.ui.Main
```

4. **Optional CLI Console Fallback**:
```powershell
java -cp out com.timetable.ui.Main --cli
```

# Smart Timetable Generator

A plain Java (JDK 17+) Swing desktop application that automatically generates conflict-free timetables for **High School (8th–10th Std)**, **Undergraduate (UG)**, and **Postgraduate (PG)** sections with dynamic real-time daily schedules.

## Default Daily Schedule (Configurable)
All start and end times are computed dynamically from the configured start time (`09:30`), period duration (`60` min), teaching period count (`6`), and break/lunch positions and lengths:
- `P1 09:30-10:30`
- `P2 10:30-11:30`
- `BREAK 11:30-11:50` (20 minutes, non-teaching)
- `P3 11:50-12:50`
- `P4 12:50-13:50`
- `LUNCH 13:50-14:30` (40 minutes, non-teaching)
- `P5 14:30-15:30`
- `P6 15:30-16:30`

## Features & Tabs
1. **Teachers**: Add/edit/delete teachers, multi-select teachable subjects, multi-select **Standards & Sections** taught with periods/week per combination, and toggle unavailable slots on a 2D time grid.
2. **Subjects**: Manage `CORE`, `LAB`, and `ELECTIVE` subjects. Key subjects receive extra weekly hours (e.g., `6` vs normal `4`) and early-period preference; labs schedule `2` consecutive non-break periods (e.g., `3` periods = 2 consecutive + 1).
3. **Classes & Sections**: Manage sections with human-readable standard labels (`8th Std A`, `10th Std B`, `UG 2nd Year CSE A`, `PG 1st Year MCA A`) and subject-teacher mappings.
4. **Generate Timetable**: Run demand-vs-capacity pre-checks, edit Schedule Settings, launch background generation (`GenerationThread` with progress bar), manage date Holidays, search Free Slots for substitutions, and export all timetables to TXT/PDF.
5. **Section-wise**: View section schedules with Subject, Teacher name, and Period time; swap slots with clash validation and `Stack`-based **UNDO**; apply 1-week teacher substitutions; export CSV or print.
6. **Teacher-wise**: View each teacher's schedule across all standards/sections (`10th Std B - Mathematics | 09:30-10:30`) plus a summary table of standards/sections handled and weekly periods.
7. **Reports**: View total weekly periods, **periods per standard**, average teacher workload, unassigned subjects, and utilization metrics.

## Sample Dataset (`data/`)
- **10 teachers**, **3 levels** (High School 8th–10th, UG, PG), **8 sections**, **12 subjects**.
- Maths, Science, English (High School) and Data Structures / Machine Learning (UG/PG) are marked as key subjects.

## How to Compile, Test, and Run
```bat
.\compile.bat
.\test.bat
.\run.bat
```
Optional CLI mode:
```bat
.\run.bat --cli
```

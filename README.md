# Smart Timetable Generator (Availability-Based)

A plain Java (JDK 17+) Swing desktop application that generates clash-free school and college timetables strictly from each teacher's **availability grid** and each class's subject requirements.

## 6-Step Workflow

1. **Step 1 — Teachers & Availability**
   - Add/edit teachers (`ID`, `Name`, `Max Periods/Day`, `Subjects they can teach`), and add teacher subjects directly with **Subject Name** + **Subject ID** (with global ID uniqueness validation and an editable `Subject ID | Subject Name` table).
   - Click cells on the **2D Availability Grid** (Mon–Sat × Periods) to toggle **Available** / **Not available**, or use **"Mark whole day unavailable"**, **"Mark period unavailable for all days"**, and **"All available"**.
   - Live total available slots counter.

2. **Step 2 — Classes**
   - Add classes with a standard label (e.g., `8th Std A`, `10th Std B`, `UG 2nd Year CSE A`, `PG 1st Year MCA A`) and level (`HIGH_SCHOOL`, `UG`, `PG`).
   - Assign subjects (`Normal`, `KEY`, `Lab`), weekly periods (`KEY` = 6, `Normal` = 4, `Lab` = 2 consecutive), and a teacher from a dropdown filtered to qualified teachers for that subject.

3. **Step 3 — Check Availability**
   - Automatic feasibility check comparing every teacher's required weekly periods vs. available slots and every class's required periods vs. available teaching slots, showing Green/Red statuses and actionable warnings.
   - Use **Load Infeasible Demo** in the header to demonstrate shortage detection, or **Load Sample Data** for the feasible 10-teacher / 8-class / 12-subject dataset.

4. **Step 4 — Generate**
   - Click **Generate Timetable** to run the backtracking constraint solver (with retry-limited heuristic fallback) on a background `Thread` with a live progress bar.
   - Editable **Schedule Settings** compute daily times dynamically from `09:30` start time, `60`-min periods, `20`-min break (`11:30-11:50`), and `40`-min lunch (`13:50-14:30`).

5. **Step 5 — View & Adjust**
   - **Class-wise Timetable**: View any class with Subject, Teacher name, and Period times. Manually swap two slots (validated against teacher availability, clashes, and daily max) with **Undo**.
   - **Teacher-wise Timetable**: View any teacher's schedule across all standards/sections (e.g., `10th Std B - Mathematics`), with **Free** periods highlighted, plus a summary table (`Standard / Section -> Subject -> Periods/Week`).

6. **Step 6 — Export**
   - Export class-wise and teacher-wise timetables to **CSV** and printable **TXT** files (with real period times included).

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

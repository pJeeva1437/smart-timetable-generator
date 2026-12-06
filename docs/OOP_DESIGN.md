# Smart Timetable Generator — OOP Design Mapping

| OOP Concept | Where Used | Implementation Details |
|---|---|---|
| **Packages** | `com.timetable.model`, `com.timetable.scheduler`, `com.timetable.exceptions`, `com.timetable.util`, `com.timetable.ui` | Clean separation of domain models, constraint solver/validation, custom exceptions, persistence/export utilities, and 6-step Swing UI. |
| **2D Arrays** | `Teacher` (`boolean[][] availableSlots`), `ClassSection` (`Slot[][] timetableGrid`, `String[][] toStringGrid()`), `ScheduleHelper` | Days × Slots 2D grids for teacher availability and class timetables. |
| **Classes & Arrays of Objects** | `Teacher`, `Subject`, `ClassSection`, `Slot`, `DataStore` | Standard encapsulation with getters/setters; collections stored simultaneously as `ArrayList<T>` and arrays (`Teacher[]`, `Subject[]`, `ClassSection[]`, `String[]`). |
| **Inheritance + Polymorphism** | `abstract class Subject` -> `NormalSubject`, `KeySubject`, `LabSubject` | Subclasses override `getPeriodsPerWeek()`, `getBlockSize()`, and `getPriority()`. |
| **Interface** | `Adjustable` (`increasePeriods(int)`, `decreasePeriods(int)`), `Schedulable` | Implemented by `Subject` classes to resize weekly hours dynamically. |
| **Custom Exceptions (`try/catch/throw/finally`)** | `TeacherUnavailableException`, `TeacherClashException`, `ClassClashException`, `OverloadedTeacherException` | Used in `ClashValidator`, `TimetableEditor`, and `ViewAdjustPanel`; `ClashValidator` unlocks its `ReentrantLock` and logs audit entries in `finally`. |
| **Enums (`values()`, `valueOf()`)** | `Day`, `Level`, `SubjectType` | Used for UI dropdowns (`values()`) and CSV/JSON deserialization (`valueOf()`). |
| **Multithreading** | `GenerationThread extends Thread` | Calls `super(...)` in constructor and runs generation in the background while updating the Swing progress bar safely. |
| **Stack** | `TimetableEditor` (`Stack<TimetableChange> undoStack`) | Pushes slot snapshots on manual swaps and pops them on **Undo**. |
| **Wrapper Classes / Autoboxing** | `ConstraintScheduler`, `ReportGenerator`, `PersistenceManager` | Uses `Integer.parseInt(...)`, `Map<String, Integer>`, and explicit `Integer.intValue()` unboxing for workload and availability totals. |

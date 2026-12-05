package com.timetable.scheduler;

import com.timetable.model.DataStore;

import java.util.function.Consumer;

/**
 * OOP CONCEPT: Multithreading (extends Thread, calling super(name) in constructor).
 * Runs timetable generation off the Swing Event Dispatch Thread so the UI remains responsive
 * and displays live progress updates.
 */
public class GenerationThread extends Thread {
    private final DataStore dataStore;
    private final Consumer<String> progressListener;
    private final Consumer<GenerationResult> completionListener;

    public GenerationThread(DataStore dataStore,
                            Consumer<String> progressListener,
                            Consumer<GenerationResult> completionListener) {
        super("SmartTimetable-Generator-Thread");
        this.dataStore = dataStore;
        this.progressListener = progressListener;
        this.completionListener = completionListener;
    }

    @Override
    public void run() {
        ConstraintScheduler scheduler = new ConstraintScheduler();
        GenerationResult result = scheduler.generate(dataStore, progressListener);
        if (completionListener != null) {
            completionListener.accept(result);
        }
    }
}

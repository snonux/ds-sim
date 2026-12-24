package core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import events.VSRegisteredEvents;
import prefs.VSDefaultPrefs;
import prefs.VSPrefs;
import simulator.VSSimulator;
import simulator.VSSimulatorVisualization;

/**
 * Tests that a simulation starts if its crash probability is already set. The
 * processes roll their random crash times as soon as they get created, so the
 * simulation time has to be known by then.
 */
class VSInitialCrashProbabilityTest {
    private static final int PROCESSES = 6;

    /* Shorter than the default, so that crashes which were rolled within the
       default time would come too late */
    private static final int SECONDS = 5;

    private VSSimulatorVisualization canvas;

    @AfterEach
    void tearDown() {
        /* Still null if the simulator failed to start */
        if (canvas != null)
            canvas.stopThread();
    }

    @Test
    @DisplayName("At 100% all processes of a new simulation crash in time")
    void allProcessesCrashAt100Percent() {
        assertCrashes(PROCESSES, 100);
    }

    @Test
    @DisplayName("At 0% no process of a new simulation crashes")
    void noProcessCrashesAt0Percent() {
        assertCrashes(0, 0);
    }

    /** Starts a new simulation and runs all tasks it has scheduled itself. */
    private void assertCrashes(int expected, int percentage) {
        VSPrefs prefs = VSDefaultPrefs.init();
        VSRegisteredEvents.init(prefs);
        prefs.setInteger("process.prob.crash", percentage);
        prefs.setInteger("sim.process.num", PROCESSES);
        prefs.setInteger("sim.seconds", SECONDS);
        canvas = new VSSimulator(prefs, null).getSimulatorCanvas();

        /* This does not race with the simulator's own thread, which runs no
           tasks as long as the simulation is paused */
        canvas.getTaskManager().runTasks(SECONDS * 1000, 0, 0);

        int crashes = 0;
        for (VSInternalProcess process : canvas.getProcessesArray()) {
            assertEquals(percentage, process.getInteger("process.prob.crash"));
            if (process.isCrashed())
                ++crashes;
        }
        assertEquals(expected, crashes);
    }
}

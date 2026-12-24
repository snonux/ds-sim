package core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import events.VSRegisteredEvents;
import prefs.VSDefaultPrefs;
import prefs.VSPrefs;
import simulator.VSSimulator;
import simulator.VSSimulatorVisualization;

/**
 * Tests when a message sent through the simulator canvas arrives. With
 * "sim.message.sendingtime.mean" enabled, which is the default, it takes the
 * mean of the transmission times of the sender and the receiver. Messages get
 * sent at the global time 0, unless a test changes the time of the sender.
 */
class VSMeanTransmissionTimeTest {
    private VSPrefs prefs;
    private VSSimulatorVisualization canvas;

    @BeforeEach
    void setUp() {
        prefs = VSDefaultPrefs.init();
        /* Otherwise only processes running the protocol receive the message */
        prefs.setBoolean("sim.messages.relevant", false);
        VSRegisteredEvents.init(prefs);
        canvas = new VSSimulator(prefs, null).getSimulatorCanvas();
    }

    @AfterEach
    void tearDown() {
        canvas.stopThread();
    }

    @Test
    @DisplayName("Times get averaged even if their sum does not fit into a long")
    void averagesTimesWithASumBeyondTheRangeOfLongs() {
        assertAll(
            () -> assertArrivesAt(1L << 62, 1L << 62, 1L << 62),
            () -> assertArrivesAt(Long.MAX_VALUE - 1,
                                  Long.MAX_VALUE, Long.MAX_VALUE - 1),
            /* Sums below the smallest long must not wrap either. A message
               with a negative transmission time arrives at once. */
            () -> assertArrivesAt(0, -(1L << 62) - 1, -(1L << 62) - 1));
    }

    @Test
    @DisplayName("Small times get averaged, and odd sums rounded down")
    void roundsOddSumsDown() {
        assertAll(
            () -> assertArrivesAt(0, 0, 0),
            () -> assertArrivesAt(0, 0, 1),
            () -> assertArrivesAt(2, 1, 3),
            () -> assertArrivesAt(1250, 500, 2001));
    }

    @Test
    @DisplayName("Means of negative times get rounded towards zero")
    void roundsMeansOfNegativeTimesTowardsZero() {
        /* Arrival times below 0 become 0, so the message has to be sent later
           to show how its negative mean gets rounded */
        canvas.getProcess(0).setGlobalTime(1000);
        assertAll(
            () -> assertArrivesAt(1000 - 3, -3, -4),
            () -> assertArrivesAt(1000 - 1, 1, -4),
            () -> assertArrivesAt(1000 + 1, -1, 4));
    }

    @Test
    @DisplayName("Mean off: only the sender's transmission time counts")
    void meanOffUsesOnlyTheSenderTime() {
        prefs.setBoolean("sim.message.sendingtime.mean", false);
        assertArrivesAt(500, 500, 2001);
    }

    /**
     * Sends a message from process 0 to process 1, and asserts that it arrives
     * exactly at the expected global time.
     */
    private void assertArrivesAt(long expected, long senderTime,
                                 long receiverTime) {
        VSInternalProcess sender = canvas.getProcess(0);
        setTransmissionTime(sender, senderTime);
        setTransmissionTime(canvas.getProcess(1), receiverTime);

        VSMessage message = new VSMessage();
        message.init(sender, "protocols.implementations.VSPingPongProtocol",
                     VSMessage.IS_SERVER_MESSAGE);
        sender.sendMessage(message);

        assertFalse(arrivesUntil(expected - 1), "arrived before " + expected);
        assertTrue(arrivesUntil(expected), "did not arrive at " + expected);
    }

    private void setTransmissionTime(VSInternalProcess process, long time) {
        process.setLong("message.sendingtime.min", time);
        process.setLong("message.sendingtime.max", time);
    }

    /** Runs all tasks up to a global time, which is included. */
    private boolean arrivesUntil(long globalTime) {
        VSInternalProcess receiver = canvas.getProcess(1);
        /* Receiving a message always increases the receiver's lamport time */
        long lamportTime = receiver.getLamportTime();
        canvas.getTaskManager().runTasks(0, 0, globalTime);
        return receiver.getLamportTime() > lamportTime;
    }
}

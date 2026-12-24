package core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import events.VSRegisteredEvents;
import prefs.VSDefaultPrefs;
import prefs.VSPrefs;
import simulator.VSLogging;
import simulator.VSSimulator;
import simulator.VSSimulatorVisualization;

/**
 * Tests the loss of messages sent to a different process through the simulator
 * canvas. With "sim.message.prob.mean" enabled the loss probabilities of the
 * sender and the receiver get averaged, otherwise only the sender's counts.
 */
class VSMessageLossTest {
    private static final String LOSS_PROBABILITY = "message.prob.outage";

    /* A message gets lost if the roll is below the loss probability. The roll
       is fixed, because with a random one a mean of 50% or 51% would lose the
       message only sometimes. */
    private static final int LOSS_ROLL = 50;

    private VSPrefs prefs;
    private VSSimulator simulator;

    @BeforeEach
    void setUp() {
        prefs = VSDefaultPrefs.init();
        /* Otherwise only processes running the protocol receive the message */
        prefs.setBoolean("sim.messages.relevant", false);
        VSRegisteredEvents.init(prefs);
        simulator = new VSSimulator(prefs, null);
    }

    @AfterEach
    void tearDown() {
        simulator.getSimulatorCanvas().stopThread();
    }

    @Test
    @DisplayName("Mean off: a message with zero loss probability gets delivered")
    void meanOffDeliversZeroLossMessage() {
        assertTrue(isDelivered(false, 0, 0));
    }

    @Test
    @DisplayName("Mean off: only the sender's loss probability counts")
    void meanOffUsesOnlyTheSenderProbability() {
        assertTrue(isDelivered(false, 0, 100),
                   "the receiver's 100% must be ignored");
        assertFalse(isDelivered(false, 100, 0),
                    "the sender's 100% must not be averaged down");
    }

    @Test
    @DisplayName("Mean on: the loss probabilities of both processes get averaged")
    void meanOnAveragesBothProbabilities() {
        assertTrue(isDelivered(true, 0, 0), "a mean of 0% must deliver");
        assertTrue(isDelivered(true, 100, 0), "a mean of 50% must deliver");
        assertFalse(isDelivered(true, 2, 100), "a mean of 51% must lose");
    }

    /**
     * Sends a message from process 0 to process 1 and runs the simulator until
     * the message must have arrived.
     *
     * @return true, if process 1 has received the message
     */
    private boolean isDelivered(boolean useMean, int senderLoss,
                                int receiverLoss) {
        VSSimulatorVisualization canvas = simulator.getSimulatorCanvas();
        /* Processes are equal if their nums are, so this one is process 0 */
        VSInternalProcess sender =
        new VSInternalProcess(prefs, 0, canvas, new VSLogging()) {
            @Override
            public synchronized int getRandomPercentage() {
                return LOSS_ROLL;
            }
        };
        VSInternalProcess receiver = canvas.getProcess(1);

        prefs.setBoolean("sim.message.prob.mean", useMean);
        sender.setInteger(LOSS_PROBABILITY, senderLoss);
        receiver.setInteger(LOSS_PROBABILITY, receiverLoss);

        VSMessage message = new VSMessage();
        message.init(sender, "protocols.implementations.VSPingPongProtocol",
                     VSMessage.IS_SERVER_MESSAGE);

        /* Receiving a message always increases the receiver's lamport time */
        long lamportTime = receiver.getLamportTime();
        sender.sendMessage(message);
        canvas.getTaskManager().runTasks(
            0, 0, prefs.getLong("message.sendingtime.max"));
        return receiver.getLamportTime() > lamportTime;
    }
}

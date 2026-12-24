package core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import events.VSRegisteredEvents;
import prefs.VSDefaultPrefs;
import prefs.VSPrefs;
import protocols.VSAbstractProtocol;
import protocols.implementations.VSTwoPhaseCommitProtocol;
import simulator.VSLogging;
import simulator.VSSimulator;
import simulator.VSSimulatorVisualization;

/**
 * Tests that configured probabilities hold at their boundaries: 0% must never
 * and 100% must always lose a message, crash a process or vote for a commit.
 */
class VSRandomPercentageTest {
    private static final int ROLLS = 10000;

    /* The fixed seed makes all rolls reproducible. Its first nextInt() is
       Integer.MIN_VALUE, which even Math.abs() leaves negative. A roll must
       not become negative too, as it would be below a probability of 0%. */
    private static final long SEED = 0xE159D0AACCC4L;

    private VSPrefs prefs;
    private VSSimulatorVisualization canvas;
    private VSInternalProcess process;

    @BeforeEach
    void setUp() {
        prefs = VSDefaultPrefs.init();
        VSRegisteredEvents.init(prefs);
        canvas = new VSSimulator(prefs, null).getSimulatorCanvas();
        process = canvas.getProcess(0);
    }

    @AfterEach
    void tearDown() {
        canvas.stopThread();
    }

    @Test
    @DisplayName("Both implementations roll exactly the 100 outcomes 0..99")
    void rollsHave100Outcomes() {
        int[] expected = IntStream.range(0, 100).toArray();
        assertAll(
            () -> assertArrayEquals(expected, outcomes(process), "internal"),
            () -> assertArrayEquals(expected, outcomes(baseProcess()), "base"));
    }

    @Test
    @DisplayName("Messages never get lost at 0% and always at 100%")
    void messageLossHoldsAtBothBoundaries() {
        assertBoundaries("message.prob.outage", () ->
                         process.getARandomMessageOutageTime(500, process));
    }

    @Test
    @DisplayName("Processes never crash at 0% and always at 100%")
    void crashHoldsAtBothBoundaries() {
        assertBoundaries("process.prob.crash", process::getARandomCrashTime);
    }

    @Test
    @DisplayName("Commit votes are never yes at 0% and always at 100%")
    void commitVoteHoldsAtBothBoundaries() {
        assertAll(
            () -> assertEquals(false, commitVote(0, 0), "lowest roll at 0%"),
            () -> assertEquals(false, commitVote(99, 99), "top roll at 99%"),
            () -> assertEquals(true, commitVote(100, 99), "top roll at 100%"));
    }

    private int[] outcomes(VSAbstractProcess roller) {
        roller.random.setSeed(SEED);
        return IntStream.generate(roller::getRandomPercentage).limit(ROLLS)
               .distinct().sorted().toArray();
    }

    /** The supplied outage or crash time is -1 if nothing happens. */
    private void assertBoundaries(String key, LongSupplier time) {
        assertAll(
            () -> assertEquals(0, countHits(key, 0, time), "at 0%"),
            () -> assertEquals(ROLLS, countHits(key, 100, time), "at 100%"));
    }

    private long countHits(String key, int percentage, LongSupplier time) {
        process.setInteger(key, percentage);
        process.random.setSeed(SEED);
        return LongStream.generate(time).limit(ROLLS)
               .filter(hit -> hit != -1).count();
    }

    /** VSInternalProcess overrides the roll of its base class. */
    private VSAbstractProcess baseProcess() {
        return new VSAbstractProcess(prefs, 0, canvas, new VSLogging()) {
            protected void updateFromPrefs_() { }
            protected void createRandomCrashTask_() { }
            protected VSAbstractProtocol getProtocolObject_(String name) {
                return null;
            }
        };
    }

    /** Lets a two-phase commit client with a fixed roll send its vote. */
    private boolean commitVote(int percentage, int roll) {
        AtomicBoolean vote = new AtomicBoolean();
        VSInternalProcess client =
        new VSInternalProcess(prefs, 0, canvas, new VSLogging()) {
            @Override
            public synchronized int getRandomPercentage() {
                return roll;
            }

            @Override
            public synchronized void sendMessage(VSMessage message) {
                vote.set(message.getBoolean("vote"));
            }
        };

        VSTwoPhaseCommitProtocol protocol = new VSTwoPhaseCommitProtocol();
        protocol.isClient(true);
        protocol.init(client);
        protocol.setInteger("ackProb", percentage);

        VSMessage request = new VSMessage();
        request.setBoolean("wantVote", true);
        protocol.onClientRecv(request);
        return vote.get();
    }
}

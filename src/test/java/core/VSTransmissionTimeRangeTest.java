package core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LongSummaryStatistics;
import java.util.stream.LongStream;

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
 * Tests that random transmission times cover the whole configured range. The
 * editor accepts any long as a bound, so the range can be wider than an int,
 * and with a negative minimum even wider than Long.MAX_VALUE.
 */
class VSTransmissionTimeRangeTest {
    private static final int ROLLS = 10000;

    /* The fixed seed makes all rolls reproducible */
    private static final long SEED = 1;

    private VSSimulatorVisualization canvas;
    private VSInternalProcess process;

    @BeforeEach
    void setUp() {
        VSPrefs prefs = VSDefaultPrefs.init();
        VSRegisteredEvents.init(prefs);
        canvas = new VSSimulator(prefs, null).getSimulatorCanvas();
        process = canvas.getProcess(0);
    }

    @AfterEach
    void tearDown() {
        canvas.stopThread();
    }

    @Test
    @DisplayName("A range as wide as the largest int gets covered")
    void coversRangeAsWideAsTheLargestInt() {
        assertCovers(500, 500L + Integer.MAX_VALUE);
    }

    @Test
    @DisplayName("Ranges wider than the largest int get covered")
    void coversRangesWiderThanTheLargestInt() {
        assertAll(
            () -> assertCovers(500, 501L + Integer.MAX_VALUE),
            /* As an int, the width of this range would be only 10 */
            () -> assertCovers(500, 510 + (1L << 32)),
            () -> assertCovers(0, Long.MAX_VALUE));
    }

    @Test
    @DisplayName("The range of all longs gets covered")
    void coversTheRangeOfAllLongs() {
        assertCovers(Long.MIN_VALUE, Long.MAX_VALUE);
    }

    @Test
    @DisplayName("Both bounds are possible transmission times")
    void includesBothBounds() {
        assertAll(
            () -> assertOutcomes(500, 502, 500, 501, 502),
            () -> assertOutcomes(Long.MAX_VALUE - 1, Long.MAX_VALUE,
                                 Long.MAX_VALUE - 1, Long.MAX_VALUE));
    }

    @Test
    @DisplayName("The smallest long works as the minimum of a narrow range")
    void includesBothBoundsFromTheSmallestLong() {
        assertOutcomes(Long.MIN_VALUE, Long.MIN_VALUE + 1,
                       Long.MIN_VALUE, Long.MIN_VALUE + 1);
    }

    @Test
    @DisplayName("Only the minimum is possible without a maximum above it")
    void emptyRangeYieldsTheMinimum() {
        assertAll(
            () -> assertOutcomes(500, 500, 500),
            () -> assertOutcomes(500, 499, 500));
    }

    /** The rolls must reach the outer percents of the range, not leave it. */
    private void assertCovers(long min, long max) {
        LongSummaryStatistics rolls = roll(min, max).summaryStatistics();
        /* Unsigned, as the width of the range can exceed Long.MAX_VALUE */
        long percent = Long.divideUnsigned(max - min, 100);
        assertAll(
            () -> assertBetween(min, min + percent, rolls.getMin()),
            () -> assertBetween(max - percent, max, rolls.getMax()));
    }

    private void assertBetween(long low, long high, long roll) {
        assertTrue(low <= roll && roll <= high,
                   roll + " is not in " + low + ".." + high);
    }

    private void assertOutcomes(long min, long max, long... expected) {
        assertArrayEquals(expected,
                          roll(min, max).distinct().sorted().toArray());
    }

    private LongStream roll(long min, long max) {
        process.setLong("message.sendingtime.min", min);
        process.setLong("message.sendingtime.max", max);
        process.random.setSeed(SEED);
        return LongStream.generate(process::getDurationTime).limit(ROLLS);
    }
}

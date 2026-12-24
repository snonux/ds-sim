package core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Container;
import java.awt.event.ActionEvent;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import javax.swing.JTextField;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import events.VSRegisteredEvents;
import prefs.VSDefaultPrefs;
import prefs.VSPrefs;
import prefs.editors.VSEditorTable;
import prefs.editors.VSProcessEditor;
import simulator.VSSimulator;

/**
 * Tests that the transmission time labels name the bounds they edit. An editor
 * labels each value with the description of its key, but a process reads the
 * keys. With swapped labels, entering a larger maximum raises the minimum above
 * the maximum instead, which makes all durations of that process the same.
 */
class VSTransmissionTimeLabelsTest {
    private static final String MIN_KEY = "message.sendingtime.min";
    private static final String MAX_KEY = "message.sendingtime.max";
    private static final String MIN_LABEL = "Min transmission time";
    private static final String MAX_LABEL = "Max transmission time";

    private VSPrefs prefs;
    private VSSimulator simulator;
    private VSInternalProcess process;

    @BeforeEach
    void setUp() {
        prefs = VSDefaultPrefs.init();
        VSRegisteredEvents.init(prefs);
        simulator = new VSSimulator(prefs, null);
        process = simulator.getSimulatorCanvas().getProcess(0);
    }

    @AfterEach
    void tearDown() {
        simulator.getSimulatorCanvas().stopThread();
    }

    @Test
    @DisplayName("Each key has its default value and the label of its own bound")
    void defaultsLabelEachKeyWithItsOwnBound() {
        assertAll(
            () -> assertEquals(MIN_LABEL, prefs.getDescription(
                                   VSPrefs.LONG_PREFIX + MIN_KEY)),
            () -> assertEquals(MAX_LABEL, prefs.getDescription(
                                   VSPrefs.LONG_PREFIX + MAX_KEY)),
            () -> assertBounds(500, 2000));
    }

    @Test
    @DisplayName("Raising the maximum in the editor keeps the minimum")
    void raisingTheMaximumKeepsTheMinimum() {
        edit(MAX_LABEL, 3000);
        long durations = LongStream.generate(process::getDurationTime)
                         .limit(100).distinct().count();
        assertAll(
            () -> assertBounds(500, 3000),
            () -> assertTrue(durations > 1, "durations must not be constant"));
    }

    @Test
    @DisplayName("Raising the minimum in the editor keeps the maximum")
    void raisingTheMinimumKeepsTheMaximum() {
        edit(MIN_LABEL, 1000);
        assertBounds(1000, 2000);
    }

    /** Enters the value next to the label in the process editor, applies it. */
    private void edit(String label, long value) {
        VSProcessEditor editor = new VSProcessEditor(prefs, process);
        VSEditorTable table = editor.getEditTable();
        int row = IntStream.range(0, table.getRowCount())
                  .filter(i -> label.equals(table.getValueAt(i, 0)))
                  .findFirst().orElseThrow();
        /* The value field shares its cell with the label of the unit */
        Container cell = (Container) table.getValueAt(row, 1);
        ((JTextField) cell.getComponent(0)).setText(Long.toString(value));
        editor.actionPerformed(new ActionEvent(
                                   editor, ActionEvent.ACTION_PERFORMED,
                                   prefs.getString("lang.takeover")));
    }

    private void assertBounds(long min, long max) {
        assertAll(
            () -> assertEquals(min, process.getLong(MIN_KEY), "minimum"),
            () -> assertEquals(max, process.getLong(MAX_KEY), "maximum"));
    }
}

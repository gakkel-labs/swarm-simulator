package fr.gakkel.swarmsimulator.swarmserver.scoring;

import java.io.PrintStream;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A progress line in the terminal while a scoring runs, redrawn in place:
 * {@code / [######..............]  3000/10000 ( 30 %) 84 s}, followed by the step in progress
 * when there is one, such as the fleet the optimizer is scoring (#231).
 *
 * <p>It costs almost nothing: one small thread wakes up 4 times per second to write one line,
 * and the simulations only increase a counter when they end.
 */
final class ProgressDisplay {

    private static final String SPINNER = "|/-\\";
    private static final int BAR_CELLS = 20;
    private static final long REFRESH_MILLISECONDS = 250;
    /**
     * The longest line, one less than the 80 columns of a small terminal: longer, it would wrap
     * and not be redrawn in place.
     */
    private static final int MAX_LINE_LENGTH = 79;
    private static final String CUT_MARK = "...";

    private final int simulationCount;
    private final PrintStream out;
    private final String countFormat;
    private final AtomicInteger doneCount = new AtomicInteger();
    private final ScheduledExecutorService refresher;
    private long startNanos = System.nanoTime();
    private int frame;
    private volatile String step = "";
    private volatile boolean started;
    // The width of the line on screen, to clear what a shorter line would leave behind.
    private int shownLength;

    ProgressDisplay(int simulationCount, PrintStream out) {
        if (simulationCount < 1) {
            throw new IllegalArgumentException(
                    "simulation count must be >= 1, got " + simulationCount);
        }
        this.simulationCount = simulationCount;
        this.out = out;
        // The count takes as many digits as the total, so the line keeps its width.
        this.countFormat = "%" + Integer.toString(simulationCount).length() + "d";
        this.refresher = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "scoring-progress");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Starts redrawing the line, 4 times per second. Call it only in a terminal: without it,
     * {@link #finish()} writes the last line once, which suits a log file.
     */
    void start() {
        startNanos = System.nanoTime();
        started = true;
        redraw();
        refresher.scheduleAtFixedRate(this::redraw, REFRESH_MILLISECONDS, REFRESH_MILLISECONDS,
                TimeUnit.MILLISECONDS);
    }

    /** The step in progress, shown after the time; empty for none. */
    void step(String stepInProgress) {
        this.step = stepInProgress;
    }

    /**
     * Runs {@code printing}, which writes whole lines, above the bar: the bar is cleared first,
     * then drawn again below. Without it, a log line would be written over the bar.
     */
    synchronized void printAbove(Runnable printing) {
        if (started && shownLength > 0) {
            out.print("\r" + " ".repeat(shownLength) + "\r");
            out.flush();
            shownLength = 0;
        }
        printing.run();
        out.flush();
        if (started) {
            redraw();
        }
    }

    /** Called by each simulation thread when one more simulation has ended. */
    void simulationDone(int doneSoFar) {
        doneCount.accumulateAndGet(doneSoFar, Math::max);
    }

    /** Stops redrawing, writes the last line and goes to the next line. */
    void finish() {
        refresher.shutdownNow();
        try {
            refresher.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        synchronized (this) {
            if (started) {
                redraw();
            } else {
                // Out of a terminal: one plain line, with no carriage return in the log file.
                out.print(render(doneCount.get(), (System.nanoTime() - startNanos) / 1e9, frame));
            }
            out.println();
            started = false;
            shownLength = 0;
        }
    }

    private synchronized void redraw() {
        double elapsedSeconds = (System.nanoTime() - startNanos) / 1e9;
        String line = render(doneCount.get(), elapsedSeconds, frame++);
        out.print("\r" + line + " ".repeat(Math.max(0, shownLength - line.length())));
        out.flush();
        shownLength = line.length();
    }

    /** The line for {@code done} ended simulations, without the carriage return. */
    String render(int done, double elapsedSeconds, int spinnerFrame) {
        int filledCells = (int) ((long) done * BAR_CELLS / simulationCount);
        String bar = "#".repeat(filledCells) + ".".repeat(BAR_CELLS - filledCells);
        int percent = (int) ((long) done * 100 / simulationCount);
        String line = String.format(Locale.ROOT, "%c [%s] " + countFormat + "/%d (%3d %%) %d s",
                SPINNER.charAt(spinnerFrame % SPINNER.length()), bar, done, simulationCount,
                percent, (long) elapsedSeconds);
        String stepInProgress = step;
        if (!stepInProgress.isEmpty()) {
            line += " | " + stepInProgress;
        }
        return line.length() <= MAX_LINE_LENGTH ? line
                : line.substring(0, MAX_LINE_LENGTH - CUT_MARK.length()) + CUT_MARK;
    }
}

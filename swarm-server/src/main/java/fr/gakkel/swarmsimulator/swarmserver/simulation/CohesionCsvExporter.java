package fr.gakkel.swarmsimulator.swarmserver.simulation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Locale;
import java.util.Objects;

/**
 * Writes the cohesion of the live swarm to a CSV file, one row per second. The computer time of
 * each row comes from the {@link Clock} given by the caller: the engine never reads the computer
 * clock itself (#206).
 */
public class CohesionCsvExporter implements Closeable {

    private static final Logger LOG = LoggerFactory.getLogger(CohesionCsvExporter.class);

    private final BufferedWriter writer;
    private final Path filePath;
    private final Clock computerClock;

    public CohesionCsvExporter(Path outputDir, Clock computerClock) throws IOException {
        this.computerClock = Objects.requireNonNull(computerClock, "computerClock");
        Files.createDirectories(outputDir);
        filePath = outputDir.resolve("cohesion-" + computerClock.millis() + ".csv");
        writer = Files.newBufferedWriter(filePath);
        writer.write("timestamp_ms,elapsed_s,cohesion_spread_m");
        writer.newLine();
        writer.flush();
        LOG.info("Cohesion CSV export started: {}", filePath);
    }

    /** One row: the computer time now, the simulation time and the cohesion spread. */
    public void record(double elapsedSeconds, double spreadMeters) {
        long timestampMs = computerClock.millis();
        try {
            // Locale.ROOT: a French system would write "1,50" and add a column to the CSV.
            writer.write(String.format(Locale.ROOT, "%d,%.2f,%.2f", timestampMs, elapsedSeconds,
                    spreadMeters));
            writer.newLine();
        } catch (IOException e) {
            LOG.warn("CSV write failed", e);
        }
    }

    public Path filePath() {
        return filePath;
    }

    @Override
    public void close() {
        try {
            writer.close();
            LOG.info("Cohesion CSV export closed: {}", filePath);
        } catch (IOException e) {
            LOG.warn("Failed to close CSV writer", e);
        }
    }
}

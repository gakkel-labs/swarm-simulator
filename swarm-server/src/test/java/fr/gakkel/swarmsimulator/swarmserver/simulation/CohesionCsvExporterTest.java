package fr.gakkel.swarmsimulator.swarmserver.simulation;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class CohesionCsvExporterTest {

    /** The computer clock, fixed at 1 s after the epoch: the test knows every timestamp. */
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.ofEpochMilli(1_000L), ZoneOffset.UTC);

    @TempDir private Path outputDirectory;

    private Locale previousLocale;

    @BeforeEach
    void setUp() {
        previousLocale = Locale.getDefault();
    }

    @AfterEach
    void tearDown() {
        Locale.setDefault(previousLocale);
    }

    @Test
    void record_withFrenchDefaultLocale_writesDotDecimalSeparator() throws IOException {
        // A French system writes "1,50" with String.format, which adds a column to the CSV.
        Locale.setDefault(Locale.FRANCE);
        CohesionCsvExporter exporter = new CohesionCsvExporter(outputDirectory, FIXED_CLOCK);

        exporter.record(1.5, 12.25);
        exporter.close();

        List<String> lines = Files.readAllLines(exporter.filePath());
        assertThat(lines).containsExactly("timestamp_ms,elapsed_s,cohesion_spread_m", "1000,1.50,12.25");
    }

    @Test
    void create_namesTheFileWithTheTimeOfTheGivenClock() throws IOException {
        CohesionCsvExporter exporter = new CohesionCsvExporter(outputDirectory, FIXED_CLOCK);
        exporter.close();

        assertThat(exporter.filePath()).isEqualTo(outputDirectory.resolve("cohesion-1000.csv"));
    }

    @Test
    void record_stampsTheRowWithTheTimeOfTheGivenClock() throws IOException {
        Clock laterClock = Clock.fixed(Instant.ofEpochMilli(61_000L), ZoneOffset.UTC);
        CohesionCsvExporter exporter = new CohesionCsvExporter(outputDirectory, laterClock);

        exporter.record(60.0, 8.0);
        exporter.close();

        assertThat(Files.readAllLines(exporter.filePath())).endsWith("61000,60.00,8.00");
    }
}

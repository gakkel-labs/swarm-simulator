package fr.gakkel.swarmsimulator.swarmserver.simulation;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class CohesionMetricTest {

    @Test
    void smoothedSigmaM_returnsZero_beforeAnyRecord() {
        CohesionMetric metric = new CohesionMetric(30);
        assertThat(metric.smoothedSpreadM()).isEqualTo(0.0);
    }

    @Test
    void smoothedSigmaM_returnsSingleValue_afterOneRecord() {
        CohesionMetric metric = new CohesionMetric(30);
        metric.record(10.0);
        assertThat(metric.smoothedSpreadM()).isCloseTo(10.0, within(1e-9));
    }

    @Test
    void smoothedSigmaM_averagesPartialWindow() {
        CohesionMetric metric = new CohesionMetric(4);
        metric.record(10.0);
        metric.record(20.0);
        assertThat(metric.smoothedSpreadM()).isCloseTo(15.0, within(1e-9));
    }

    @Test
    void smoothedSigmaM_averagesFullWindow() {
        CohesionMetric metric = new CohesionMetric(3);
        metric.record(10.0);
        metric.record(20.0);
        metric.record(30.0);
        assertThat(metric.smoothedSpreadM()).isCloseTo(20.0, within(1e-9));
    }

    @Test
    void smoothedSigmaM_dropsOldestOnOverflow() {
        CohesionMetric metric = new CohesionMetric(3);
        metric.record(10.0);
        metric.record(20.0);
        metric.record(30.0);
        metric.record(40.0); // drops 10
        assertThat(metric.smoothedSpreadM()).isCloseTo(30.0, within(1e-9));
    }

    @Test
    void constructor_rejectsZeroWindowSize() {
        assertThatThrownBy(() -> new CohesionMetric(0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

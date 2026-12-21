package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class DroneKnowledgeTest {

    private static final SearchArea SEARCH_AREA = new SearchArea(100, 50);

    private static final DroneIdentity IDENTITY = TestIdentities.of(0, 1,
            new MovementLimits(1.5, 10, 1, 1.5, 15, 6000));

    private static Motion atRest(double east) {
        return new Motion(new Vector3D(east, -50, 25), Vector3D.ZERO);
    }

    private static KnownDrone known(int launchIndex, double east) {
        return new KnownDrone(launchIndex, atRest(east));
    }

    private static DroneKnowledge knowledge(Motion own, List<KnownDrone> otherDrones) {
        return knowledge(own, otherDrones, 0, List.of());
    }

    private static DroneKnowledge knowledge(Motion own, List<KnownDrone> otherDrones,
                                            double clockSeconds, List<DroneMessage> heard) {
        return new DroneKnowledge(IDENTITY, own, otherDrones, SEARCH_AREA, 100, List.of(),
                Optional.empty(), clockSeconds, heard);
    }

    @Nested
    class NeighborsWithin {

        @Test
        void neighborsWithin_returnsTheDronesInTheRadius_inTheirOrder() {
            DroneKnowledge knowledge =
                    knowledge(atRest(50), List.of(known(1, 55), known(2, 90), known(3, 45)));

            List<KnownDrone> neighbors = knowledge.neighborsWithin(10.0);

            assertThat(neighbors).containsExactly(known(1, 55), known(3, 45));
        }

        @Test
        void neighborsWithin_droneExactlyOnTheRadius_isANeighbor() {
            DroneKnowledge knowledge = knowledge(atRest(50), List.of(known(1, 60)));

            assertThat(knowledge.neighborsWithin(10.0)).containsExactly(known(1, 60));
        }

        @Test
        void neighborsWithin_negativeRadius_throwsIllegalArgumentException() {
            DroneKnowledge knowledge = knowledge(atRest(50), List.of());

            assertThatThrownBy(() -> knowledge.neighborsWithin(-1.0))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void create_listChangedAfterwards_keepsWhatTheDroneKnew() {
        List<KnownDrone> otherDrones = new ArrayList<>(List.of(known(1, 55)));
        DroneKnowledge knowledge = knowledge(atRest(50), otherDrones);

        otherDrones.clear();

        assertThat(knowledge.otherDrones()).containsExactly(known(1, 55));
    }

    @Test
    void create_negativeClock_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> knowledge(atRest(50), List.of(), -1, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("clock");
    }

    @Test
    void create_messagesChangedAfterwards_keepsWhatTheDroneHeard() {
        List<DroneMessage> heard = new ArrayList<>(List.of(new DroneMessage.StripCenter(1, 120)));
        DroneKnowledge knowledge = knowledge(atRest(50), List.of(), 60, heard);

        heard.clear();

        assertThat(knowledge.messagesHeard()).containsExactly(new DroneMessage.StripCenter(1, 120));
        assertThat(knowledge.clockSeconds()).isEqualTo(60);
    }
}

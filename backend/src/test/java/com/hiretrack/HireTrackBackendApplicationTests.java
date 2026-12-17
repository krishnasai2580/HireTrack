package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.hiretrack.controller.HealthController;

class HireTrackBackendApplicationTests {

    @Test
    void healthEndpointReportsBackendStatusWithoutConnectingToDatabase() {
        var response = new HealthController().health();

        assertThat(response)
                .containsEntry("status", "UP")
                .containsEntry("application", "HireTrack API")
                .containsEntry("database", "not-checked");
    }
}
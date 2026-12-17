package com.hiretrack.dto.response;

public record RecruiterDashboardResponse(
        long totalJobs,
        long openJobs,
        long totalApplications,
        long upcomingInterviews) {
}

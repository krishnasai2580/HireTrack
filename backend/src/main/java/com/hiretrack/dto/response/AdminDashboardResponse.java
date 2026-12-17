package com.hiretrack.dto.response;

public record AdminDashboardResponse(
        long totalStudents,
        long totalRecruiters,
        long totalCompanies,
        long pendingCompanies,
        long verifiedCompanies,
        long rejectedCompanies,
        long totalJobs,
        long openJobs,
        long totalApplications,
        long totalInterviews) {
}

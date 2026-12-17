package com.hiretrack.repository;

import java.util.List;

import com.hiretrack.entity.Interview;
import com.hiretrack.entity.InterviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;

public interface InterviewRepository extends JpaRepository<Interview, Long> {
    List<Interview> findAllByApplication_Id(Long applicationId);
    long countByApplication_Job_Company_IdAndInterviewStatusAndInterviewDateGreaterThanEqual(
            Long companyId, InterviewStatus status, LocalDateTime from);
}

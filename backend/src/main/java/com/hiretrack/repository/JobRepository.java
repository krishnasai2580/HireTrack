package com.hiretrack.repository;

import java.util.List;

import com.hiretrack.entity.Job;
import com.hiretrack.entity.JobStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobRepository extends JpaRepository<Job, Long> {
    List<Job> findAllByCompany_Id(Long companyId);
    List<Job> findAllByJobStatus(JobStatus jobStatus);
    List<Job> findAllByTitle(String title);
    List<Job> findAllByTitleContainingIgnoreCase(String title);
    long countByJobStatus(JobStatus jobStatus);
    long countByCompany_Id(Long companyId);
    long countByCompany_IdAndJobStatus(Long companyId, JobStatus jobStatus);
    @EntityGraph(attributePaths = "company")
    Page<Job> findAllByCompany_Id(Long companyId, Pageable pageable);
    @EntityGraph(attributePaths = "company")
    Page<Job> findAll(Pageable pageable);
}

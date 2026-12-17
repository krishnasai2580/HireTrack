package com.hiretrack.repository;

import java.util.List;

import com.hiretrack.entity.Application;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationRepository extends JpaRepository<Application, Long> {
    List<Application> findAllByStudent_Id(Long studentId);
    List<Application> findAllByJob_Id(Long jobId);
    boolean existsByStudent_IdAndJob_Id(Long studentId, Long jobId);
    long countByJob_Company_Id(Long companyId);
    @EntityGraph(attributePaths = {"student", "job"})
    Page<Application> findAll(Pageable pageable);
}

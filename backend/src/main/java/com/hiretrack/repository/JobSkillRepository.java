package com.hiretrack.repository;

import java.util.List;
import com.hiretrack.entity.JobSkill;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobSkillRepository extends JpaRepository<JobSkill, Long> {
    List<JobSkill> findAllByJob_Id(Long jobId);
    boolean existsByJob_IdAndSkillNameIgnoreCase(Long jobId, String skillName);
}
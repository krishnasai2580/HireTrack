package com.hiretrack.service;

import java.util.List;
import com.hiretrack.dto.request.JobSkillRequest;
import com.hiretrack.dto.response.JobSkillResponse;
import com.hiretrack.entity.Job;
import com.hiretrack.entity.JobSkill;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.JobRepository;
import com.hiretrack.repository.JobSkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobSkillService {
    private final JobSkillRepository skills;
    private final JobRepository jobs;
    public JobSkillService(JobSkillRepository skills, JobRepository jobs) { this.skills = skills; this.jobs = jobs; }

    @Transactional
    public JobSkillResponse add(JobSkillRequest request) {
        if (skills.existsByJob_IdAndSkillNameIgnoreCase(request.jobId(), request.skillName().trim()))
            throw new ConflictException("That skill is already listed for this job.");
        Job job = jobs.findById(request.jobId()).orElseThrow(() -> new ResourceNotFoundException("Job not found: " + request.jobId()));
        return toResponse(skills.save(new JobSkill(job, request.skillName().trim())));
    }

    @Transactional(readOnly = true)
    public List<JobSkillResponse> findByJobId(Long jobId) {
        if (!jobs.existsById(jobId)) throw new ResourceNotFoundException("Job not found: " + jobId);
        return skills.findAllByJob_Id(jobId).stream().map(this::toResponse).toList();
    }

    private JobSkillResponse toResponse(JobSkill s) { return new JobSkillResponse(s.getId(), s.getJob().getId(), s.getSkillName()); }
}
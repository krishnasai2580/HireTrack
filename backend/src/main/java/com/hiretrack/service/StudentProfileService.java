package com.hiretrack.service;

import com.hiretrack.dto.request.StudentProfileRequest;
import com.hiretrack.dto.response.StudentProfileResponse;
import com.hiretrack.entity.StudentProfile;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.StudentProfileRepository;
import com.hiretrack.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentProfileService {
    private final StudentProfileRepository profiles;
    private final UserRepository users;

    public StudentProfileService(StudentProfileRepository profiles, UserRepository users) {
        this.profiles = profiles;
        this.users = users;
    }

    @Transactional
    public StudentProfileResponse create(Long userId, StudentProfileRequest request) {
        if (profiles.findByUser_Id(userId).isPresent()) throw new ConflictException("A student profile already exists for this user.");
        User user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (user.getRole() != UserRole.STUDENT) throw new com.hiretrack.exception.InvalidOperationException("The selected user does not have the student role.");
        StudentProfile profile = new StudentProfile(user);
        apply(profile, request);
        return toResponse(profiles.save(profile));
    }

    @Transactional
    public StudentProfileResponse update(Long userId, StudentProfileRequest request) {
        StudentProfile profile = profiles.findByUser_Id(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found for user: " + userId));
        apply(profile, request);
        return toResponse(profiles.save(profile));
    }

    @Transactional(readOnly = true)
    public StudentProfileResponse getByUserId(Long userId) {
        return profiles.findByUser_Id(userId).map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found for user: " + userId));
    }

    private void apply(StudentProfile profile, StudentProfileRequest request) {
        profile.updateProfile(request.registrationNumber(), request.department(), request.graduationYear(),
                request.cgpa(), request.resumeUrl(), request.bio());
    }

    private StudentProfileResponse toResponse(StudentProfile p) {
        return new StudentProfileResponse(p.getId(), p.getUser().getId(), p.getRegistrationNumber(), p.getDepartment(),
                p.getGraduationYear(), p.getCgpa(), p.getResumeUrl(), p.getBio());
    }
}
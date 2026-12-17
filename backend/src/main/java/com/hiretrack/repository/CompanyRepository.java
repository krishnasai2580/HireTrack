package com.hiretrack.repository;

import java.util.List;

import com.hiretrack.entity.Company;
import com.hiretrack.entity.VerificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    List<Company> findAllByVerificationStatus(VerificationStatus verificationStatus);
    long countByVerificationStatus(VerificationStatus verificationStatus);
    Page<Company> findAll(Pageable pageable);
}

package com.hiretrack.repository;

import java.util.List;
import java.util.Optional;

import com.hiretrack.entity.Company;
import com.hiretrack.entity.VerificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select company from Company company where company.id = :companyId")
    Optional<Company> lockById(@Param("companyId") Long companyId);

    List<Company> findAllByVerificationStatus(VerificationStatus verificationStatus);
    long countByVerificationStatus(VerificationStatus verificationStatus);
    Page<Company> findAll(Pageable pageable);
}

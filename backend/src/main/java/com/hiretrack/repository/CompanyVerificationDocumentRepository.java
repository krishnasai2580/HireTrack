package com.hiretrack.repository;

import java.util.List;
import java.util.Optional;
import com.hiretrack.entity.CompanyVerificationDocument;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyVerificationDocumentRepository extends JpaRepository<CompanyVerificationDocument, Long> {
    List<CompanyVerificationDocument> findAllByCompany_IdOrderByUploadedAtDescIdDesc(Long companyId);
    Optional<CompanyVerificationDocument> findByIdAndCompany_Id(Long id, Long companyId);
    boolean existsByCompany_Id(Long companyId);
}

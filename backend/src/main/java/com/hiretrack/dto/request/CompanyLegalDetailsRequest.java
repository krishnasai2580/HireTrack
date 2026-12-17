package com.hiretrack.dto.request;

import java.time.LocalDate;
import com.hiretrack.entity.CompanyLegalForm;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CompanyLegalDetailsRequest(
        @NotBlank @Size(max = 200) String legalName,
        @NotNull CompanyLegalForm legalForm,
        @Pattern(regexp = "(?i)^[A-Z0-9]{7}([A-Z0-9]{14})?$") String cinLlpin,
        @Pattern(regexp = "^$|(?i)^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][A-Z0-9]Z[A-Z0-9]$") String gstin,
        @NotBlank @Email @Size(max = 254) String officialBusinessEmail,
        @NotBlank @Size(max = 2000) String registeredAddress,
        LocalDate incorporationDate) { }

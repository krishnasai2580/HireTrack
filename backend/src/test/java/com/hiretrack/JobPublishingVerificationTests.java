package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Optional;
import com.hiretrack.dto.request.JobStatusRequest;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.EmploymentType;
import com.hiretrack.entity.Job;
import com.hiretrack.entity.JobStatus;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.repository.JobRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.service.JobService;
import org.junit.jupiter.api.Test;

class JobPublishingVerificationTests {
    @Test
    void recruiterCannotPublishForUnverifiedCompanyButCanPublishAfterVerification() throws Exception {
        Company company = new Company("Example Co");
        setId(company, 5L);
        User user = new User("Recruiter", "recruiter@example.com", "encoded", UserRole.RECRUITER);
        setId(user, 8L);
        Job job = new Job(company, "Developer", "Role", EmploymentType.FULL_TIME);
        setId(job, 11L);
        RecruiterProfile profile = new RecruiterProfile(user, company, "HR");
        JobService service = service(profile, job);

        assertThatThrownBy(() -> service.changeStatusForRecruiter(8L, 11L, new JobStatusRequest(JobStatus.OPEN)))
                .isInstanceOf(InvalidOperationException.class);
        assertThat(job.getJobStatus()).isEqualTo(JobStatus.DRAFT);

        company.changeVerificationStatus(VerificationStatus.VERIFIED);
        assertThat(service.changeStatusForRecruiter(8L, 11L, new JobStatusRequest(JobStatus.OPEN)).jobStatus())
                .isEqualTo(JobStatus.OPEN);
    }

    private static JobService service(RecruiterProfile recruiter, Job job) {
        RecruiterProfileRepository recruiters = (RecruiterProfileRepository) Proxy.newProxyInstance(
                RecruiterProfileRepository.class.getClassLoader(), new Class<?>[]{RecruiterProfileRepository.class},
                (proxy, method, args) -> method.getName().equals("findByUser_Id")
                        ? Optional.of(recruiter) : objectMethod(proxy, method.getName(), args));
        JobRepository jobs = (JobRepository) Proxy.newProxyInstance(JobRepository.class.getClassLoader(),
                new Class<?>[]{JobRepository.class}, (proxy, method, args) -> {
                    if (method.getName().equals("findById")) return Optional.of(job);
                    if (method.getName().equals("save")) return args[0];
                    return objectMethod(proxy, method.getName(), args);
                });
        return new JobService(jobs, recruiters);
    }

    private static void setId(Object target, Long id) throws Exception {
        Field field = target.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(target, id);
    }

    private static Object objectMethod(Object proxy, String name, Object[] args) {
        return switch (name) {
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "test-proxy";
            default -> null;
        };
    }
}

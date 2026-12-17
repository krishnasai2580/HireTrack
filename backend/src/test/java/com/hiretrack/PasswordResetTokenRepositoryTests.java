package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;

import com.hiretrack.entity.PasswordResetToken;
import com.hiretrack.repository.PasswordResetTokenRepository;
import jakarta.persistence.LockModeType;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

class PasswordResetTokenRepositoryTests {
    @Test
    void tokenHashLookupUsesEntityPropertyAndPessimisticWriteLock() throws ReflectiveOperationException {
        Method lookup = PasswordResetTokenRepository.class.getMethod("lockByTokenHash", String.class);

        assertThat(lookup.getAnnotation(Lock.class).value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
        assertThat(lookup.getAnnotation(Query.class).value())
                .isEqualTo("select resetToken from PasswordResetToken resetToken where resetToken.tokenHash = :tokenHash");
        assertThat(lookup.getParameters()[0].getAnnotation(Param.class).value()).isEqualTo("tokenHash");
        assertThat(PasswordResetToken.class.getDeclaredField("tokenHash")).isNotNull();
    }
}

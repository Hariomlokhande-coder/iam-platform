package com.iamplatform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.iamplatform.audit.AuditService;
import com.iamplatform.exception.ApiException;
import com.iamplatform.exception.ErrorCode;
import com.iamplatform.support.TestProperties;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

@ExtendWith(MockitoExtension.class)
class LoginProtectionServiceTest {

    private static final String EMAIL = "someone@example.com";

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private LoginAttemptRepository attempts;

    @Mock
    private AuditService auditService;

    private LoginProtectionService service;

    @BeforeEach
    void setUp() {
        service = new LoginProtectionService(redis, attempts, auditService, TestProperties.create());
    }

    @Test
    @DisplayName("lets the attempt through when there is no lock")
    void allowsWhenNotLocked() {
        when(redis.getExpire(anyString(), eq(TimeUnit.SECONDS))).thenReturn(-2L);

        assertThatCode(() -> service.assertNotLocked(EMAIL)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("refuses a locked address and says how many seconds are left")
    void reportsTimeLeft() {
        when(redis.getExpire(anyString(), eq(TimeUnit.SECONDS))).thenReturn(843L);

        ApiException error = catchThrowableOfType(() -> service.assertNotLocked(EMAIL), ApiException.class);

        assertThat(error.code()).isEqualTo(ErrorCode.ACCOUNT_LOCKED);
        assertThat(error.details()).containsEntry("retryAfterSeconds", 843L);
    }

    @Test
    @DisplayName("never reports a zero-second wait while the lock is still there")
    void roundsSubSecondUp() {
        when(redis.getExpire(anyString(), eq(TimeUnit.SECONDS))).thenReturn(0L);

        ApiException error = catchThrowableOfType(() -> service.assertNotLocked(EMAIL), ApiException.class);

        assertThat(error.details()).containsEntry("retryAfterSeconds", 1L);
    }

    @Test
    @DisplayName("refuses a lock with no expiry without promising a time")
    void lockWithoutExpiry() {
        when(redis.getExpire(anyString(), eq(TimeUnit.SECONDS))).thenReturn(-1L);

        ApiException error = catchThrowableOfType(() -> service.assertNotLocked(EMAIL), ApiException.class);

        assertThat(error.code()).isEqualTo(ErrorCode.ACCOUNT_LOCKED);
        assertThat(error.details()).isEmpty();
    }
}

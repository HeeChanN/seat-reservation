package com.example.seat_reservation.retry;

import org.hibernate.StaleObjectStateException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;

@DisplayName("ExponentialBackoffRetryPolicy 단위 테스트")
class ExponentialBackoffRetryPolicyTest {

    private RetryConfig config;
    private ExponentialBackoffRetryPolicy retryPolicy;

    @BeforeEach
    void setUp() {
        config = RetryConfig.builder()
                .maxAttempts(3)
                .initialBackoffMs(10)
                .multiplier(2.0)
                .maxBackoffMs(100)
                .build();
        retryPolicy = new ExponentialBackoffRetryPolicy(config);
    }

    @Test
    @DisplayName("첫 시도 성공: 재시도 없이 즉시 반환")
    void execute_FirstAttemptSuccess_NoRetry() {
        // Given
        AtomicInteger attempts = new AtomicInteger(0);

        // When
        String result = retryPolicy.execute(() -> {
            attempts.incrementAndGet();
            return "success";
        });

        // Then
        assertThat(result).isEqualTo("success");
        assertThat(attempts.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("재시도 후 성공: ObjectOptimisticLockingFailureException 2번 발생 후 성공")
    void execute_RetryAfterOptimisticLockFailure_Success() {
        // Given
        AtomicInteger attempts = new AtomicInteger(0);

        // When
        String result = retryPolicy.execute(() -> {
            int attempt = attempts.incrementAndGet();
            if (attempt <= 2) {
                throw new ObjectOptimisticLockingFailureException("Version mismatch", null);
            }
            return "success on attempt " + attempt;
        });

        // Then
        assertThat(result).isEqualTo("success on attempt 3");
        assertThat(attempts.get()).isEqualTo(3);
    }

    @Test
    @DisplayName("재시도 후 성공: StaleObjectStateException 발생 후 성공")
    void execute_RetryAfterStaleObjectException_Success() {
        // Given
        AtomicInteger attempts = new AtomicInteger(0);

        // When
        String result = retryPolicy.execute(() -> {
            int attempt = attempts.incrementAndGet();
            if (attempt == 1) {
                throw new StaleObjectStateException("Stale object", null);
            }
            return "success";
        });

        // Then
        assertThat(result).isEqualTo("success");
        assertThat(attempts.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("재시도 소진: maxAttempts 초과 시 RetryExhaustedException 발생")
    void execute_ExhaustedRetries_ThrowsRetryExhaustedException() {
        // Given
        AtomicInteger attempts = new AtomicInteger(0);

        // When & Then
        assertThatThrownBy(() -> retryPolicy.execute(() -> {
            attempts.incrementAndGet();
            throw new ObjectOptimisticLockingFailureException("Version mismatch", null);
        }))
                .isInstanceOf(RetryExhaustedException.class)
                .hasMessageContaining("Operation failed after 3 attempts");

        assertThat(attempts.get()).isEqualTo(3);
    }

    @Test
    @DisplayName("재시도 불가능한 예외: 즉시 전파")
    void execute_NonRetryableException_ThrowsImmediately() {
        // Given
        AtomicInteger attempts = new AtomicInteger(0);

        // When & Then
        assertThatThrownBy(() -> retryPolicy.execute(() -> {
            attempts.incrementAndGet();
            throw new IllegalArgumentException("Invalid argument");
        }))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid argument");

        // Non-retryable exception이므로 재시도 없이 1번만 시도
        assertThat(attempts.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("Backoff 계산: 지수 증가 확인")
    void execute_BackoffCalculation_ExponentialIncrease() {
        // Given
        RetryConfig testConfig = RetryConfig.builder()
                .maxAttempts(5)
                .initialBackoffMs(10)
                .multiplier(2.0)
                .maxBackoffMs(1000)
                .build();
        ExponentialBackoffRetryPolicy testPolicy = new ExponentialBackoffRetryPolicy(testConfig);
        AtomicInteger attempts = new AtomicInteger(0);

        long startTime = System.currentTimeMillis();

        // When
        assertThatThrownBy(() -> testPolicy.execute(() -> {
            attempts.incrementAndGet();
            throw new ObjectOptimisticLockingFailureException("Version mismatch", null);
        }))
                .isInstanceOf(RetryExhaustedException.class);

        long duration = System.currentTimeMillis() - startTime;

        // Then
        // 총 backoff = 10 + 20 + 40 + 80 = 150ms
        // 여유를 두고 100ms 이상, 500ms 이하로 검증 (시스템 부하 고려)
        assertThat(duration).isGreaterThanOrEqualTo(100);
        assertThat(duration).isLessThan(500);
        assertThat(attempts.get()).isEqualTo(5);
    }

    @Test
    @DisplayName("Conservative 설정: 빠른 실패")
    void execute_ConservativeConfig_FailsFast() {
        // Given
        RetryPolicy conservative = new ExponentialBackoffRetryPolicy(RetryConfig.conservative());
        AtomicInteger attempts = new AtomicInteger(0);

        // When & Then
        assertThatThrownBy(() -> conservative.execute(() -> {
            attempts.incrementAndGet();
            throw new ObjectOptimisticLockingFailureException("Version mismatch", null);
        }))
                .isInstanceOf(RetryExhaustedException.class);

        // Conservative는 3번 시도
        assertThat(attempts.get()).isEqualTo(3);
    }

    @Test
    @DisplayName("Aggressive 설정: 더 많은 재시도")
    void execute_AggressiveConfig_MoreRetries() {
        // Given
        RetryPolicy aggressive = new ExponentialBackoffRetryPolicy(RetryConfig.aggressive());
        AtomicInteger attempts = new AtomicInteger(0);

        // When & Then
        assertThatThrownBy(() -> aggressive.execute(() -> {
            attempts.incrementAndGet();
            throw new ObjectOptimisticLockingFailureException("Version mismatch", null);
        }))
                .isInstanceOf(RetryExhaustedException.class);

        // Aggressive는 7번 시도
        assertThat(attempts.get()).isEqualTo(7);
    }
}

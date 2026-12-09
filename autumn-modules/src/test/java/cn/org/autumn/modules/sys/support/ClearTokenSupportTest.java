package cn.org.autumn.modules.sys.support;

import cn.org.autumn.exception.AException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClearTokenSupportTest {

    @AfterEach
    void reset() {
        ClearTokenSupport.resetForTests();
    }

    @Test
    void validateNewToken_rejectsShort() {
        assertThrows(AException.class, () -> ClearTokenSupport.validateNewToken("abc"));
        ClearTokenSupport.validateNewToken("abcd");
        ClearTokenSupport.validateNewToken("sixteen-chars-ok");
    }

    @Test
    void lockDuration_growsUntilCap() {
        assertEquals(0L, ClearTokenSupport.lockDurationMsForFailureCount(1));
        assertEquals(0L, ClearTokenSupport.lockDurationMsForFailureCount(4));
        assertEquals(ClearTokenSupport.LOCK_BASE_MS,
                ClearTokenSupport.lockDurationMsForFailureCount(ClearTokenSupport.FREE_ATTEMPTS));
        assertEquals(ClearTokenSupport.LOCK_BASE_MS * 2,
                ClearTokenSupport.lockDurationMsForFailureCount(ClearTokenSupport.FREE_ATTEMPTS + 1));
        assertEquals(ClearTokenSupport.LOCK_BASE_MS * 4,
                ClearTokenSupport.lockDurationMsForFailureCount(ClearTokenSupport.FREE_ATTEMPTS + 2));
        assertEquals(ClearTokenSupport.LOCK_MAX_MS,
                ClearTokenSupport.lockDurationMsForFailureCount(ClearTokenSupport.FREE_ATTEMPTS + 20));
    }

    @Test
    void matches_allowsFreeAttemptsThenLocks() {
        String secret = "secret-token-here";
        assertTrue(ClearTokenSupport.matches(secret, secret, "ok"));

        for (int i = 1; i < ClearTokenSupport.FREE_ATTEMPTS; i++) {
            assertFalse(ClearTokenSupport.matches(secret, "wrong-" + i, "lock-me"));
            assertEquals(0L, ClearTokenSupport.remainingLockSeconds("lock-me"));
            assertEquals(i, ClearTokenSupport.failureCount("lock-me"));
        }

        // 第 FREE_ATTEMPTS 次失败触发锁定
        assertFalse(ClearTokenSupport.matches(secret, "wrong-trigger", "lock-me"));
        assertTrue(ClearTokenSupport.remainingLockSeconds("lock-me") > 0);
        AException locked = assertThrows(AException.class, () ->
                ClearTokenSupport.matches(secret, "wrong-while-locked", "lock-me"));
        assertEquals(429, locked.getCode());
        assertTrue(locked.getMessage().contains("秒后再试"));
    }

    @Test
    void success_clearsFailures() {
        String secret = "secret-token-here";
        for (int i = 0; i < 3; i++) {
            assertFalse(ClearTokenSupport.matches(secret, "bad-" + i, "recover"));
        }
        assertEquals(3, ClearTokenSupport.failureCount("recover"));
        assertTrue(ClearTokenSupport.matches(secret, secret, "recover"));
        assertEquals(0, ClearTokenSupport.failureCount("recover"));
        assertEquals(0L, ClearTokenSupport.remainingLockSeconds("recover"));
    }

    @Test
    void assertMatches_blankCountsAsFailure() {
        ClearTokenSupport.assertMatches("configured-token", "configured-token", "blank-key");
        for (int i = 1; i < ClearTokenSupport.FREE_ATTEMPTS; i++) {
            AException bad = assertThrows(AException.class, () ->
                    ClearTokenSupport.assertMatches("configured-token", " ", "blank-key"));
            assertEquals(403, bad.getCode());
        }
        AException locked = assertThrows(AException.class, () ->
                ClearTokenSupport.assertMatches("configured-token", " ", "blank-key"));
        assertEquals(429, locked.getCode());
    }

    @Test
    void assertMatches_lockingFailureReturns429() {
        String secret = "secret-token-here";
        for (int i = 1; i < ClearTokenSupport.FREE_ATTEMPTS; i++) {
            final String wrong = "x-" + i;
            AException bad = assertThrows(AException.class, () ->
                    ClearTokenSupport.assertMatches(secret, wrong, "assert-lock"));
            assertEquals(403, bad.getCode());
        }
        AException locked = assertThrows(AException.class, () ->
                ClearTokenSupport.assertMatches(secret, "x-trigger", "assert-lock"));
        assertEquals(429, locked.getCode());
    }
}

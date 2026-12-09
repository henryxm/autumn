package cn.org.autumn.modules.sys.support;

import cn.org.autumn.exception.AException;
import org.apache.commons.lang3.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * clearToken / 临时安全密码：常量时间比较、最短长度、失败次数×时间递增锁定。
 *
 * <h3>防暴破算法（按 {@code clientKey}，通常为通道前缀 + IP）</h3>
 * <ul>
 *   <li><b>免费试错</b>：统计窗口内连续错误未达 {@link #FREE_ATTEMPTS} 时不锁定</li>
 *   <li><b>统计窗口</b>：距上次失败超过 {@link #WINDOW_MS} 则清零计数，开启新窗口</li>
 *   <li><b>递增锁定</b>：达到免费次数后每次再失败锁定，时长
 *       {@code min(LOCK_BASE_MS × 2^(failures - FREE_ATTEMPTS), LOCK_MAX_MS)}
 *       （第 5 次错锁 1 分钟，第 6 次 2 分钟，第 7 次 4 分钟…上限 1 小时）</li>
 *   <li><b>锁期内</b>：直接 429，文案含剩余秒数；不计额外失败</li>
 *   <li><b>锁到期</b>：不自动清零失败次数（防突发重试立刻打满），下一次错误继续升级锁定</li>
 *   <li><b>成功</b>：立即清除该 key 全部状态</li>
 * </ul>
 */
public final class ClearTokenSupport {

    public static final int MIN_LENGTH = 4;
    public static final int MAX_LENGTH = 256;

    /** 窗口内允许的错误次数；达到该次数即开始锁定。 */
    public static final int FREE_ATTEMPTS = 5;
    /** 失败统计窗口（毫秒）；超时无失败则计数清零。 */
    public static final long WINDOW_MS = 15 * 60 * 1000L;
    /** 首次触发锁定的基础时长（毫秒）。 */
    public static final long LOCK_BASE_MS = 60 * 1000L;
    /** 单次锁定时长上限（毫秒）。 */
    public static final long LOCK_MAX_MS = 60 * 60 * 1000L;

    private static final ConcurrentHashMap<String, FailureWindow> FAILURES = new ConcurrentHashMap<>();

    private ClearTokenSupport() {
    }

    public static void validateNewToken(String token) {
        if (StringUtils.isBlank(token)) {
            throw new AException("请填写清除确认令牌", 400);
        }
        if (token.length() < MIN_LENGTH || token.length() > MAX_LENGTH) {
            throw new AException("清除确认令牌长度须为 " + MIN_LENGTH + "～" + MAX_LENGTH, 400);
        }
        if (token.chars().anyMatch(Character::isWhitespace)) {
            throw new AException("清除确认令牌不能包含空白字符", 400);
        }
    }

    /**
     * 常量时间比较；失败按次数×时间递增锁定。{@code clientKey} 建议为通道前缀 + IP。
     *
     * @return true 匹配成功
     */
    public static boolean matches(String configured, String provided, String clientKey) {
        assertNotLocked(clientKey);
        boolean ok = constantTimeEquals(configured, provided);
        if (ok) {
            clearFailures(clientKey);
            return true;
        }
        recordFailure(clientKey);
        return false;
    }

    public static void assertMatches(String configured, String provided, String clientKey) {
        if (StringUtils.isBlank(configured)) {
            throw new AException("清除确认令牌未配置", 403);
        }
        assertNotLocked(clientKey);
        if (StringUtils.isBlank(provided)) {
            recordFailure(clientKey);
            assertNotLocked(clientKey);
            throw new AException("清除确认令牌不正确", 403);
        }
        if (!matches(configured, provided, clientKey)) {
            // 本次失败可能刚触发锁定：优先返回 429，避免调用方立刻再试
            assertNotLocked(clientKey);
            throw new AException("清除确认令牌不正确", 403);
        }
    }

    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        byte[] left = a.getBytes(StandardCharsets.UTF_8);
        byte[] right = b.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(left, right);
    }

    public static void assertNotLocked(String clientKey) {
        long remainSec = remainingLockSeconds(clientKey);
        if (remainSec > 0) {
            throw new AException("尝试次数过多，请 " + remainSec + " 秒后再试", 429);
        }
    }

    /** 剩余锁定秒数；未锁定返回 0。 */
    public static long remainingLockSeconds(String clientKey) {
        String key = StringUtils.defaultIfBlank(clientKey, "-");
        FailureWindow w = FAILURES.get(key);
        if (w == null) {
            return 0L;
        }
        long remainMs = w.lockedUntilMs - System.currentTimeMillis();
        if (remainMs <= 0L) {
            return 0L;
        }
        return Math.max(1L, (remainMs + 999L) / 1000L);
    }

    /** 当前窗口内已累计失败次数（测试/诊断用）。 */
    public static int failureCount(String clientKey) {
        FailureWindow w = FAILURES.get(StringUtils.defaultIfBlank(clientKey, "-"));
        return w == null ? 0 : w.failures.get();
    }

    public static void clearFailures(String clientKey) {
        FAILURES.remove(StringUtils.defaultIfBlank(clientKey, "-"));
    }

    /** 测试用：清空失败窗口。 */
    public static void resetForTests() {
        FAILURES.clear();
    }

    /**
     * 计算第 {@code failureCount} 次失败应施加的锁定时长。
     * {@code failureCount < FREE_ATTEMPTS} 时返回 0（不锁）。
     */
    public static long lockDurationMsForFailureCount(int failureCount) {
        if (failureCount < FREE_ATTEMPTS) {
            return 0L;
        }
        int stage = failureCount - FREE_ATTEMPTS;
        long duration = LOCK_BASE_MS;
        for (int i = 0; i < stage; i++) {
            if (duration >= LOCK_MAX_MS / 2) {
                return LOCK_MAX_MS;
            }
            duration *= 2L;
        }
        return Math.min(duration, LOCK_MAX_MS);
    }

    private static void recordFailure(String clientKey) {
        String key = StringUtils.defaultIfBlank(clientKey, "-");
        long now = System.currentTimeMillis();
        prune(now);
        FAILURES.compute(key, (k, prev) -> {
            FailureWindow w = prev == null ? new FailureWindow() : prev;
            if (w.lockedUntilMs > now) {
                // 锁期内不计额外失败，避免无意义堆叠
                return w;
            }
            if (w.lastFailureMs > 0L && now - w.lastFailureMs > WINDOW_MS) {
                w.failures.set(0);
            }
            int n = w.failures.incrementAndGet();
            w.lastFailureMs = now;
            long lockMs = lockDurationMsForFailureCount(n);
            if (lockMs > 0L) {
                w.lockedUntilMs = now + lockMs;
            }
            return w;
        });
    }

    private static void prune(long now) {
        if (FAILURES.size() < 256) {
            return;
        }
        Iterator<Map.Entry<String, FailureWindow>> it = FAILURES.entrySet().iterator();
        while (it.hasNext()) {
            FailureWindow w = it.next().getValue();
            boolean unlocked = w.lockedUntilMs < now;
            boolean stale = w.lastFailureMs > 0L && now - w.lastFailureMs > WINDOW_MS * 2;
            if (unlocked && stale) {
                it.remove();
            }
        }
    }

    private static final class FailureWindow {
        final AtomicInteger failures = new AtomicInteger();
        volatile long lastFailureMs;
        volatile long lockedUntilMs;
    }
}

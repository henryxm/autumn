package cn.org.autumn.modules.sys.service;

import cn.org.autumn.utils.RedisExpireUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.authc.LockedAccountException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * 密码登录失败锁定：同一账号短时间内多次失败后暂时拒绝。
 */
@Slf4j
@Service
public class LoginAttemptService {

    private static final int MAX_FAIL = 5;
    private static final long WINDOW_SECONDS = 900;
    private static final String FAIL_PREFIX = "login:fail:";
    private static final String LOCK_PREFIX = "login:lock:";

    @Autowired(required = false)
    StringRedisTemplate stringRedisTemplate;

    public void assertUnlocked(String account) {
        if (isLocked(account))
            throw new LockedAccountException("尝试次数过多，请稍后再试");
    }

    public boolean isLocked(String account) {
        if (StringUtils.isBlank(account) || stringRedisTemplate == null)
            return false;
        try {
            return StringUtils.isNotBlank(stringRedisTemplate.opsForValue().get(LOCK_PREFIX + normalize(account)));
        } catch (Exception e) {
            log.warn("读取登录锁定失败:{}", e.getMessage());
            return false;
        }
    }

    public void onFailure(String account) {
        if (StringUtils.isBlank(account) || stringRedisTemplate == null)
            return;
        try {
            String normalized = normalize(account);
            String key = FAIL_PREFIX + normalized;
            long fails = RedisExpireUtil.incrementAndExpireIfFirst(stringRedisTemplate, key, WINDOW_SECONDS, TimeUnit.SECONDS);
            if (fails >= MAX_FAIL)
                RedisExpireUtil.setWithExpire(stringRedisTemplate, LOCK_PREFIX + normalized, "1", WINDOW_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("写入登录失败计数失败:{}", e.getMessage());
        }
    }

    public void onSuccess(String account) {
        if (StringUtils.isBlank(account) || stringRedisTemplate == null)
            return;
        try {
            String normalized = normalize(account);
            stringRedisTemplate.delete(FAIL_PREFIX + normalized);
            stringRedisTemplate.delete(LOCK_PREFIX + normalized);
        } catch (Exception e) {
            log.warn("清理登录锁定失败:{}", e.getMessage());
        }
    }

    private String normalize(String account) {
        return account.trim().toLowerCase();
    }
}

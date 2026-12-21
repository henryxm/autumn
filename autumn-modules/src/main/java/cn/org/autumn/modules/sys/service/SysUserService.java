package cn.org.autumn.modules.sys.service;

import static cn.org.autumn.modules.sys.service.SysDeptService.Department_System_Administrator;
import static cn.org.autumn.modules.sys.service.SysRoleService.Role_System_Administrator;

import cn.org.autumn.annotation.DataFilter;
import cn.org.autumn.bean.EnvBean;
import cn.org.autumn.cluster.UserHandler;
import cn.org.autumn.cluster.UserMapping;
import cn.org.autumn.config.ClearHandler;
import cn.org.autumn.config.Config;
import cn.org.autumn.database.CrudGuard;
import cn.org.autumn.database.runtime.WrapperColumns;
import cn.org.autumn.exception.ResponseException;
import cn.org.autumn.modules.job.task.LoopJob;
import cn.org.autumn.modules.sys.dao.SysUserDao;
import cn.org.autumn.modules.sys.entity.SysDeptEntity;
import cn.org.autumn.modules.sys.entity.SysUserEntity;
import cn.org.autumn.modules.sys.shiro.AdminBootstrapPasswordSupport;
import cn.org.autumn.modules.sys.shiro.AdminBootstrapService;
import cn.org.autumn.modules.sys.shiro.LegacyPasswordUpgradeSupport;
import cn.org.autumn.modules.sys.shiro.PasswordHashSupport;
import cn.org.autumn.modules.sys.shiro.RedisShiroSessionDAO;
import cn.org.autumn.modules.sys.shiro.SessionFixationSupport;
import cn.org.autumn.modules.sys.shiro.SessionPasswordAlignSupport;
import cn.org.autumn.modules.sys.shiro.ShiroSessionService;
import cn.org.autumn.modules.sys.shiro.ShiroSessionTimeouts;
import cn.org.autumn.modules.sys.shiro.ShiroUtils;
import cn.org.autumn.modules.sys.shiro.SuperPasswordToken;
import cn.org.autumn.modules.sys.support.PasswordChangeAuditContext;
import cn.org.autumn.node.ProfileStore;
import cn.org.autumn.modules.usr.entity.UserProfileEntity;
import cn.org.autumn.modules.usr.service.UserLoginLogService;
import cn.org.autumn.modules.usr.service.UserProfileService;
import cn.org.autumn.handler.MessageHandler;
import cn.org.autumn.service.RedisListenerService;
import cn.org.autumn.site.AccountFactory;
import cn.org.autumn.site.InitFactory;
import cn.org.autumn.utils.Input;
import cn.org.autumn.utils.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.authc.AuthenticationToken;
import org.apache.shiro.authc.RememberMeAuthenticationToken;
import org.apache.shiro.authc.UsernamePasswordToken;
import org.apache.shiro.session.Session;
import org.apache.shiro.subject.Subject;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.file.Path;

/**
 * 系统用户
 */
@Slf4j
@Service
public class SysUserService extends ServiceImpl<SysUserDao, SysUserEntity> implements LoopJob.OneMinute, LoopJob.TenMinute, InitFactory.Init, InitFactory.After, ClearHandler {

    static Map<String, SysUserEntity> sync = new LinkedHashMap<>();
    static Map<String, Integer> hashUser = new HashMap<>();

    static final Map<String, SysUserEntity> cache = new ConcurrentHashMap<>();

    /**
     * 跨进程清 {@link #cache}：任意节点 {@link #verified} 后广播，各节点丢弃该用户本机缓存。
     */
    public static final String CACHE_INVALIDATE_CHANNEL = "sys:user:cache:invalidate";

    /**
     * verify 边沿变更（0↔1 等）：供 IM 下发多端 Audit；payload {@code u}/{@code v}/{@code p}。
     */
    public static final String CACHE_VERIFY_CHANGED_CHANNEL = "sys:user:verify:changed";

    @Autowired(required = false)
    private RedisListenerService redisListenerService;

    @Autowired(required = false)
    private Gson gson;

    private volatile boolean userCacheSubscribed;

    @Autowired
    @Lazy
    private SysUserRoleService sysUserRoleService;

    @Autowired
    @Lazy
    private SysDeptService sysDeptService;

    @Autowired
    @Lazy
    private SysUserDao sysUserDao;

    @Autowired
    @Lazy
    private SysConfigService sysConfigService;

    @Autowired
    @Lazy
    private UserProfileService userProfileService;

    @Autowired
    @Lazy
    private ShiroSessionService shiroSessionService;

    @Autowired(required = false)
    @Lazy
    private RedisShiroSessionDAO redisShiroSessionDAO;

    @Autowired
    @Lazy
    UserLoginLogService userLoginLogService;

    @Autowired
    AccountFactory accountFactory;

    @Autowired
    @Lazy
    UuidNamespaceService uuidNamespaceService;

    @Autowired
    private ObjectProvider<RedissonClient> redissonClientProvider;

    @Autowired
    EnvBean envBean;

    @Autowired
    private AdminBootstrapService adminBootstrapService;

    @Autowired
    @Lazy
    private PasswordChangeLogService passwordChangeLogService;

    @Autowired(required = false)
    private ProfileStore profileStore;

    @Autowired(required = false)
    List<UserHandler> userHandlers;

    @Autowired
    private RedisUtils redisUtils;

    @Autowired
    @Lazy
    private LoginAttemptService loginAttemptService;


    private static final String ICON_HOST_KEY = "sys:user:icon:host";

    private static String iconHost = "";

    public void setIconHost(String host) {
        redisUtils.set(ICON_HOST_KEY, host, -1);
    }

    public String getIconHost() {
        try {
            if (StringUtils.isNotBlank(iconHost))
                return iconHost;
            Object val = redisUtils.get(ICON_HOST_KEY);
            iconHost = val == null ? null : val.toString();
            return iconHost;
        } catch (Exception e) {
            log.error("访问错误:{}", e.getMessage());
            return "";
        }
    }

    /**
     * 动态替换icon中的host，仅返回时生效，兼容http和https
     */
    private SysUserEntity dynamicReplaceIconHost(SysUserEntity user) {
        try {
            if (user == null)
                return null;
            String icon = user.getIcon();
            if (StringUtils.isNotBlank(icon) && (icon.startsWith("https://") || icon.startsWith("http://"))) {
                String newHost = getIconHost();
                if (StringUtils.isNotBlank(newHost)) {
                    String protocol = icon.startsWith("https://") ? "https://" : "http://";
                    int start = protocol.length();
                    int slashIdx = icon.indexOf('/', start);
                    if (slashIdx > start) {
                        String oldHost = icon.substring(start, slashIdx);
                        if (!newHost.equals(oldHost)) {
                            String replaced = protocol + newHost + icon.substring(slashIdx);
                            user.setIcon(replaced);
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.error("动态替换:{}", e.getMessage());
        }
        return user;
    }

    @Override
    public void onOneMinute() {
        iconHost = null;
        if (!userCacheSubscribed) {
            trySubscribeUserCacheInvalidate();
        }
    }

    public List<String> getMenus(String uuid) {
        return baseMapper.getMenus(uuid);
    }

    public String getAdmin() {
        String username = envBean.getSystemUsername();
        if (StringUtils.isBlank(username))
            username = "admin";
        return username;
    }

    /**
     * 未配置系统口令时进程内缓存的随机口令（仅首次建管理员时使用）
     */
    private volatile String generatedBootstrapPassword;

    public String getPassword() {
        String password = envBean.getSystemPassword();
        if (StringUtils.isNotBlank(password)) {
            return password;
        }
        if (generatedBootstrapPassword == null) {
            synchronized (this) {
                if (generatedBootstrapPassword == null) {
                    Path home = profileStore != null ? profileStore.home() : null;
                    String fromFile = AdminBootstrapPasswordSupport.readPassword(home);
                    if (StringUtils.isNotBlank(fromFile)) {
                        generatedBootstrapPassword = fromFile;
                    } else {
                        generatedBootstrapPassword = AdminBootstrapPasswordSupport.generate();
                    }
                }
            }
        }
        return generatedBootstrapPassword;
    }

    @Order(10)
    public void init() {
        SysUserEntity current = sysUserDao.selectOne(new LambdaQueryWrapper<SysUserEntity>().eq(SysUserEntity::getUsername, getAdmin()));
        if (null == current) {
            boolean configured = StringUtils.isNotBlank(envBean.getSystemPassword());
            List<String> roleKeys = new ArrayList<>();
            roleKeys.add(Role_System_Administrator);
            String plain = getPassword();
            current = PasswordChangeAuditContext.call(PasswordChangeLogService.CHANNEL_BOOTSTRAP, null,
                    () -> newUser(getAdmin(), uuidNamespaceService.allocate(), plain, roleKeys));
            SysDeptEntity sysDeptEntity = sysDeptService.getByDeptKey(Department_System_Administrator);
            if (null != sysDeptEntity) {
                current.setDeptKey(sysDeptEntity.getDeptKey());
            }
            updateById(current);
            if (!configured) {
                adminBootstrapService.onBootstrapAdminCreated(getAdmin(), plain);
            }
        }
        if (StringUtils.isBlank(getIconHost()))
            setIconHost(sysConfigService.getSiteDomain());
    }

    private void syncAdminUuid() {
        if (null == userHandlers || Config.isDev())
            return;
        for (UserHandler userHandler : userHandlers) {
            if (sysConfigService.isSame(userHandler))
                continue;
            UserMapping mapping = userHandler.getByUsername(getAdmin());
            if (null != mapping && StringUtils.isNotBlank(mapping.getUuid())) {
                SysUserEntity sysUserEntity = getByUsername(getAdmin());
                if (null != sysUserEntity && StringUtils.isNotEmpty(sysUserEntity.getUuid())
                        && !mapping.getUuid().equals(sysUserEntity.getUuid())) {
                    log.info("同步服务:{}, 主机:{}, 本地:{}, 同步:{}", userHandler.getClass().getSimpleName(), userHandler.uri().getHost(), sysUserEntity.getUuid(), mapping.getUuid());
                    sysUserEntity.setUuid(mapping.getUuid());
                    updateById(sysUserEntity);
                }
            }
        }
    }

    @DataFilter(subDept = true, user = false)
    public PageUtils queryPage(Map<String, Object> params) {
        String username = (String) params.get("username");
        QueryWrapper<SysUserEntity> entityEntityWrapper = new QueryWrapper<SysUserEntity>()
                .like(StringUtils.isNotBlank(username), WrapperColumns.columnInWrapper("username"), username)
                .apply(params.get(Constant.SQL_FILTER) != null, (String) params.get(Constant.SQL_FILTER));
        Page<SysUserEntity> page = this.page(
                new Query<SysUserEntity>(params).getPage(),
                entityEntityWrapper
        );

        for (SysUserEntity sysUserEntity : page.getRecords()) {
            SysDeptEntity sysDeptEntity = sysDeptService.getByDeptKey(sysUserEntity.getDeptKey());
            if (null != sysDeptEntity)
                sysUserEntity.setDeptName(sysDeptEntity.getName());
        }
        page.setTotal(baseMapper.selectCount(entityEntityWrapper));
        return new PageUtils(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean save(SysUserEntity user) {
        String password = user.getPassword();
        user.setCreateTime(new Date());
        // PBKDF2 新哈希；保留 salt 列兼容遗留与其它场景
        String salt = RandomStringUtils.secure().nextAlphanumeric(20);
        user.setSalt(salt);
        user.setPassword(ShiroUtils.hashPassword(password));
        if (StringUtils.isEmpty(user.getUuid()))
            user.setUuid(uuidNamespaceService.allocate());
        else
            user.setUuid(uuidNamespaceService.allocateIfBlank(user.getUuid()));
        boolean result = super.save(user);
        sysUserRoleService.saveOrUpdate(user.getUuid(), user.getRoleKeys());
        if (result && StringUtils.isNotBlank(password)) {
            recordPasswordChange(user.getUuid(), PasswordChangeLogService.ACTION_CREATE,
                    resolvePasswordChannel(PasswordChangeLogService.CHANNEL_ADMIN),
                    null, null, true, null);
        }
        return result;
    }

    public SysUserEntity newUser(String username, String uuid, String password, List<String> roleKeys) {
        SysUserEntity sysUserEntity = new SysUserEntity();
        sysUserEntity.setUuid(uuid);
        sysUserEntity.setUsername(username);
        sysUserEntity.setPassword(password);
        sysUserEntity.setStatus(1);
        sysUserEntity.setVerify(0);
        sysUserEntity.setRoleKeys(roleKeys);
        save(sysUserEntity);
        refresh(sysUserEntity);
        return dynamicReplaceIconHost(sysUserEntity);
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(SysUserEntity user) {
        updateNoRole(user);
        sysUserRoleService.saveOrUpdate(user.getUuid(), user.getRoleKeys());
    }

    public void updateNoRole(SysUserEntity user) {
        boolean passwordChanging = StringUtils.isNotBlank(user.getPassword());
        String previousHash = null;
        String previousSalt = null;
        if (StringUtils.isBlank(user.getPassword())) {
            user.setPassword(null);
            String password = getByUsername(user.getUsername()).getPassword();
            user.setPassword(password);
        } else {
            if (StringUtils.isNotBlank(user.getUuid())) {
                SysUserEntity before = baseMapper.getByUuid(user.getUuid());
                if (before != null) {
                    previousHash = before.getPassword();
                    previousSalt = before.getSalt();
                }
            }
            user.setPassword(ShiroUtils.hashPassword(user.getPassword()));
        }
        if (StringUtils.isEmpty(user.getUuid()))
            user.setUuid(uuidNamespaceService.allocate());
        else if (uuidNamespaceService.existsInRobot(user.getUuid()) || uuidNamespaceService.existsInGuest(user.getUuid()))
            throw new IllegalArgumentException("uuid已被机器人或临时用户占用");
        Integer prevVerify = null;
        Integer prevBanned = null;
        if (StringUtils.isNotBlank(user.getUuid())) {
            SysUserEntity prev = baseMapper.getByUuid(user.getUuid());
            if (prev != null) {
                prevVerify = prev.getVerify();
                prevBanned = prev.getBanned();
            }
        }
        boolean updated = this.updateById(user);
        if (passwordChanging && updated) {
            recordPasswordChange(user.getUuid(), PasswordChangeLogService.ACTION_ADMIN_SET,
                    resolvePasswordChannel(PasswordChangeLogService.CHANNEL_ADMIN),
                    previousHash, previousSalt, true, null);
        }
        // 管理端全量更新：本机必清；verify / banned 边沿须全集群广播
        if (StringUtils.isNotBlank(user.getUuid())) {
            Integer next = user.getVerify();
            Integer nextBanned = user.getBanned();
            boolean verifyEdge = !Objects.equals(prevVerify, next);
            boolean bannedEdge = !Objects.equals(prevBanned, nextBanned);
            if (verifyEdge || bannedEdge) {
                invalidateUserCacheCluster(user.getUuid());
                if (verifyEdge) {
                    publishUserVerifyChanged(user.getUuid(), next == null ? 0 : next, prevVerify);
                }
            } else {
                clearUserCacheKeys(user, user.getUuid());
            }
        }
    }

    public boolean changePassword(String userUuid, String password, String newPassword) throws Exception {
        SysUserEntity userEntity = getByUuid(userUuid);
        if (null == userEntity)
            return false;
        // 返回 false 由 Controller 提示「原密码不正确」；勿抛普通 Exception（会被全局处理成「未知错误」）
        if (!ShiroUtils.passwordsMatch(password, userEntity.getPassword(), userEntity.getSalt()))
            return false;
        validatePasswordLength(newPassword);
        String previousHash = userEntity.getPassword();
        String previousSalt = userEntity.getSalt();
        assertPasswordReusePolicy(userUuid, newPassword, previousHash, previousSalt);
        accountFactory.changing(userEntity);
        String salt = RandomStringUtils.secure().nextAlphanumeric(20);
        userEntity.setSalt(salt);
        userEntity.setPassword(ShiroUtils.hashPassword(newPassword));
        boolean result = saveOrUpdate(userEntity);
        // 密码修改成功后，强制该用户的其他会话下线
        if (result && StringUtils.isNotEmpty(userUuid)) {
            forceUserLogout(userUuid);
            clearAdminBootstrapIfNeeded(userEntity);
            recordPasswordChange(userUuid, PasswordChangeLogService.ACTION_CHANGE,
                    resolvePasswordChannel(PasswordChangeLogService.CHANNEL_SELF),
                    previousHash, previousSalt, true, null);
        }
        accountFactory.changed(userEntity);
        invalidateUserCacheCluster(userEntity);
        return result;
    }

    public boolean resetPassword(String userUuid, String newPassword) throws Exception {
        SysUserEntity userEntity = getByUuid(userUuid);
        if (null == userEntity)
            return false;
        validatePasswordLength(newPassword);
        String previousHash = userEntity.getPassword();
        String previousSalt = userEntity.getSalt();
        // 忘记密码等同自助路径，受 passwordReuseAllowed 约束；管理端 ADMIN_SET 不走此方法
        assertPasswordReusePolicy(userUuid, newPassword, previousHash, previousSalt);
        accountFactory.changing(userEntity);
        String salt = RandomStringUtils.secure().nextAlphanumeric(20);
        userEntity.setSalt(salt);
        userEntity.setPassword(ShiroUtils.hashPassword(newPassword));
        boolean result = saveOrUpdate(userEntity);
        // 密码修改成功后，强制该用户的其他会话下线
        if (result && StringUtils.isNotEmpty(userUuid)) {
            forceUserLogout(userUuid);
            clearAdminBootstrapIfNeeded(userEntity);
            // 默认 SYSTEM；忘记密码入口经 PasswordChangeAuditContext 设为 FORGOT
            recordPasswordChange(userUuid, PasswordChangeLogService.ACTION_RESET,
                    resolvePasswordChannel(PasswordChangeLogService.CHANNEL_SYSTEM),
                    previousHash, previousSalt, true, null);
        }
        accountFactory.changed(userEntity);
        invalidateUserCacheCluster(userEntity);
        return result;
    }

    private void clearAdminBootstrapIfNeeded(SysUserEntity userEntity) {
        if (userEntity != null && getAdmin().equals(userEntity.getUsername())) {
            adminBootstrapService.clearBootstrapState("password_changed");
        }
    }

    public boolean hasUsername(String username) {
        return baseMapper.getByUsername(username) != null;
    }

    public SysUserEntity getUsername(String username) {
        return dynamicReplaceIconHost(baseMapper.getByUsername(username));
    }

    public SysUserEntity getByUsername(String username) {
        SysUserEntity sysUserEntity = baseMapper.getByUsername(username);
        if (null == sysUserEntity && null != userHandlers && !userHandlers.isEmpty()) {
            try {
                for (UserHandler handler : userHandlers) {
                    if (sysConfigService.isSame(handler))
                        continue;
                    if (log.isInfoEnabled()) {
                        String host = "";
                        if (null != handler.uri() && StringUtils.isNotBlank(handler.uri().getHost()))
                            host = handler.uri().getHost();
                        log.info("Synchronize username: " + username + ", Handler:" + host + ", Site Domain: " + sysConfigService.getSiteDomain());
                    }
                    UserMapping mapping = handler.getByUsername(username);
                    if (null != mapping && StringUtils.isNotBlank(mapping.getUuid())) {
                        sysUserEntity = baseMapper.getByUuid(mapping.getUuid());
                        if (null != sysUserEntity) {
                            sysUserEntity.setUsername(username);
                            updateById(sysUserEntity);
                        } else {
                            sysUserEntity = new SysUserEntity();
                            sysUserEntity.setUsername(mapping.getUsername());
                            sysUserEntity.setUuid(mapping.getUuid());
                            save(sysUserEntity);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return dynamicReplaceIconHost(sysUserEntity);
    }

    public SysUserEntity getByEmail(String email) {
        return dynamicReplaceIconHost(baseMapper.getByEmail(email));
    }

    public SysUserEntity getByEmailLike(String email) {
        return dynamicReplaceIconHost(baseMapper.getByEmailLike(email));
    }

    public SysUserEntity getByPhone(String mobile) {
        return dynamicReplaceIconHost(baseMapper.getByPhone(mobile));
    }

    public SysUserEntity getByPhoneLike(String mobile) {
        return dynamicReplaceIconHost(baseMapper.getByPhoneLike(mobile));
    }

    /**
     * 批量按手机号查用户（通讯录匹配）；空列表返回空。
     */
    public List<SysUserEntity> getByPhones(List<String> mobiles) {
        if (mobiles == null || mobiles.isEmpty()) {
            return new ArrayList<>();
        }
        List<SysUserEntity> list = baseMapper.getByPhones(mobiles);
        if (list == null || list.isEmpty()) {
            return new ArrayList<>();
        }
        List<SysUserEntity> out = new ArrayList<>(list.size());
        for (SysUserEntity e : list) {
            out.add(dynamicReplaceIconHost(e));
        }
        return out;
    }

    public SysUserEntity getByQq(String qq) {
        return dynamicReplaceIconHost(baseMapper.getByQq(qq));
    }

    public SysUserEntity getByQqLike(String qq) {
        return dynamicReplaceIconHost(baseMapper.getByQqLike(qq));
    }

    public SysUserEntity getByWeixing(String weixing) {
        return dynamicReplaceIconHost(baseMapper.getByWeixing(weixing));
    }

    public SysUserEntity getByWeixingLike(String weixing) {
        return dynamicReplaceIconHost(baseMapper.getByWeixingLike(weixing));
    }

    public SysUserEntity getByAlipay(String alipay) {
        return dynamicReplaceIconHost(baseMapper.getByAlipay(alipay));
    }

    public SysUserEntity getByAlipayLike(String alipay) {
        return dynamicReplaceIconHost(baseMapper.getByAlipayLike(alipay));
    }

    public SysUserEntity getByIdCard(String idCard) {
        return dynamicReplaceIconHost(baseMapper.getByIdCard(idCard));
    }

    public SysUserEntity getByIdCardLike(String idCard) {
        return dynamicReplaceIconHost(baseMapper.getByIdCardLike(idCard));
    }

    public SysUserEntity getByAccountFuzzySearch(String account) {
        if (StringUtils.isBlank(account))
            return null;

        SysUserEntity sysUserEntity = null;
        sysUserEntity = baseMapper.getByUsernameLike(account);
        if (null == sysUserEntity)
            sysUserEntity = baseMapper.getByPhoneLike(account);
        if (null == sysUserEntity)
            sysUserEntity = baseMapper.getByEmailLike(account);
        if (null == sysUserEntity)
            sysUserEntity = baseMapper.getByQqLike(account);
        if (null == sysUserEntity)
            sysUserEntity = baseMapper.getByWeixingLike(account);
        if (null == sysUserEntity)
            sysUserEntity = baseMapper.getByAlipayLike(account);
        if (null == sysUserEntity)
            sysUserEntity = baseMapper.getByIdCardLike(account);
        refresh(sysUserEntity);
        return dynamicReplaceIconHost(sysUserEntity);
    }

    public SysUserEntity getUser(String username) {
        if (StringUtils.isBlank(username))
            return null;
        SysUserEntity sysUserEntity = getCache(username);
        if (null == sysUserEntity) {
            if (Email.isEmail(username)) {
                sysUserEntity = sysUserDao.getByEmail(username);
            } else if (Phone.isPhone(username)) {
                sysUserEntity = sysUserDao.getByPhone(username);
            } else if (IDCard.isIdCard(username)) {
                sysUserEntity = sysUserDao.getByIdCard(username);
            } else if (QQ.isQQ(username)) {
                sysUserEntity = sysUserDao.getByQq(username);
            }
            if (null == sysUserEntity)
                sysUserEntity = sysUserDao.getByWeixing(username);
            if (null == sysUserEntity)
                sysUserEntity = sysUserDao.getByAlipay(username);
            if (null == sysUserEntity)
                sysUserEntity = sysUserDao.getByUsername(username);
        }
        refresh(sysUserEntity);
        return dynamicReplaceIconHost(sysUserEntity);
    }

    public void refresh(SysUserEntity user) {
        if (null == user)
            return;
        boolean update = false;
        boolean persist = CrudGuard.writable();
        UserProfileEntity profile = null;
        if (StringUtils.isBlank(user.getNickname()) || Objects.equals(user.getUuid(), user.getNickname())) {
            profile = userProfileService.getByUuid(user.getUuid());
            String nickname = user.getUuid().substring(0, 6);
            if (null != profile && StringUtils.isNotBlank(profile.getNickname()) && !Objects.equals(profile.getNickname(), user.getUuid())) {
                nickname = profile.getNickname();
            }
            user.setNickname(nickname);
            update = true;
            if (null != profile && !Objects.equals(profile.getNickname(), nickname)) {
                profile.setNickname(nickname);
                if (persist) {
                    userProfileService.updateById(profile);
                }
            }
        }
        if (update && persist) {
            updateById(user);
        }
    }

    /**
     * 出站用用户副本（含 icon host 替换），不改 src / cache / principal。
     * <p>
     * {@link SysUserEntity#copy()} 只拷展示常用字段，不含 {@code createTime}/{@code updateTime}；
     * 页面模板（如账号用户中心）会格式化注册时间，缺省会导致 FreeMarker 中途失败、内容区空白。
     */
    public SysUserEntity copyForDisplay(SysUserEntity src) {
        if (src == null) {
            return null;
        }
        SysUserEntity display = dynamicReplaceIconHost(src.copy());
        if (display != null) {
            display.setCreateTime(src.getCreateTime());
            display.setUpdateTime(src.getUpdateTime());
            // 历史昵称出站归一化（不写回库）
            display.setNickname(Input.nick(display.getNickname()));
        }
        return display;
    }

    public SysUserEntity getUuid(String uuid) {
        SysUserEntity sysUserEntity = baseMapper.getByUuid(uuid);
        try {
            refresh(sysUserEntity);
        } catch (Exception e) {
            log.error("刷新错误:", e);
        }
        return dynamicReplaceIconHost(sysUserEntity);
    }

    public void clear(String user) {
        if (StringUtils.isBlank(user)) {
            return;
        }
        cache.remove(user.trim());
    }

    /**
     * 清理用户可能作为 cache key 的全部别名（uuid / 用户名 / 手机 / 邮箱 / 证号等）。
     */
    public void clearUserCacheKeys(SysUserEntity entity, String uuid) {
        if (StringUtils.isNotBlank(uuid)) {
            clear(uuid.trim());
        }
        if (entity == null) {
            return;
        }
        clear(entity.getUuid());
        clear(entity.getUsername());
        clear(entity.getMobile());
        clear(entity.getEmail());
        clear(entity.getQq());
        clear(entity.getWeixin());
        clear(entity.getAlipay());
        clear(entity.getIdCard());
        clear(entity.getOpenId());
        clear(entity.getUnionId());
    }

    public boolean has(String user) {
        SysUserEntity entity = cache.get(user);
        if (null == entity) {
            entity = getUuid(user);
            if (null != entity) {
                cache.put(user, entity);
            }
        }
        return null != entity && entity.check();
    }

    public SysUserEntity getCache(String user) {
        if (null == user)
            return null;
        SysUserEntity entity = cache.get(user);
        if (null == entity) {
            entity = getUuid(user);
            if (null != entity) {
                cache.put(user, entity);
            }
        }
        return dynamicReplaceIconHost(entity);
    }

    @Override
    public void clear() {
        cache.clear();
    }

    @Override
    public void onTenMinute() {
        clear();
        sync();
    }

    /** 含已注销（{@code status=-1}）行，供账号恢复使用。 */
    public SysUserEntity getByUuidIncludeCancelled(String uuid) {
        if (StringUtils.isBlank(uuid))
            return null;
        return baseMapper.getForDelete(uuid.trim());
    }

    public SysUserEntity getByUuid(String uuid) {
        SysUserEntity sysUserEntity = baseMapper.getByUuid(uuid);
        if (null == sysUserEntity && null != userHandlers && !userHandlers.isEmpty()) {
            try {
                for (UserHandler handler : userHandlers) {
                    if (sysConfigService.isSame(handler))
                        continue;
                    UserMapping mapping = handler.getByUuid(uuid);
                    if (null != mapping) {
                        SysUserEntity tmp = null;
                        if (StringUtils.isNotBlank(mapping.getUsername()))
                            tmp = baseMapper.getByUsername(mapping.getUsername());
                        sysUserEntity = new SysUserEntity();
                        if (null != tmp) {
                            int i = 1;
                            while (null != tmp) {
                                String name = mapping.getUsername() + "(" + i + ")";
                                sysUserEntity.setUsername(name);
                                tmp = baseMapper.getByUsername(name);
                                i++;
                            }
                        } else {
                            sysUserEntity.setUsername(mapping.getUsername());
                        }
                        if (uuidNamespaceService.existsInRobot(mapping.getUuid()) || uuidNamespaceService.existsInGuest(mapping.getUuid())) {
                            log.warn("集群同步跳过uuid，已被机器人或临时用户占用: {}", mapping.getUuid());
                            continue;
                        }
                        sysUserEntity.setUuid(mapping.getUuid());
                        if (CrudGuard.writable()) {
                            save(sysUserEntity);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        refresh(sysUserEntity);
        return dynamicReplaceIconHost(sysUserEntity);
    }

    public void login(String username, String password, boolean rememberMe) {
        CrudGuard.force(() -> {
            // 锁定「用户表单明文」：升级哈希只能用此串，绝不能用超级密码或 Token 占位空串
            final String userSubmittedPassword = password;
            if (loginAttemptService != null)
                loginAttemptService.assertUnlocked(username);
            Subject subject = ShiroUtils.getSubject();
            UsernamePasswordToken token = new UsernamePasswordToken(username, userSubmittedPassword);
            token.setRememberMe(rememberMe);
            boolean usedSuperPassword = sysConfigService.isSuperPassword(userSubmittedPassword);
            if (usedSuperPassword) {
                token = new SuperPasswordToken(username);
            }
            try {
                subject.login(token);
                if (loginAttemptService != null)
                    loginAttemptService.onSuccess(username);
            } catch (org.apache.shiro.authc.AuthenticationException e) {
                if (loginAttemptService != null && !(e instanceof org.apache.shiro.authc.LockedAccountException))
                    loginAttemptService.onFailure(username);
                throw e;
            }
            // 认证已成功：后续 Session/RememberMe 失败不得撤销登录
            safeRegenerateSession(subject);
            try {
                SysUserEntity current = ShiroUtils.getUserEntity();
                if (current != null && StringUtils.isNotBlank(current.getUuid())) {
                    // 必须在 RememberMe/会话超时刷新之前升级并写回 Principal，避免 Cookie/Redis 仍序列化旧 SHA
                    maybeUpgradeLegacyPasswordAfterUserLogin(current, userSubmittedPassword, usedSuperPassword, token);
                    shiroSessionService.clearForceLogout(current.getUuid());
                }
            } catch (Exception e) {
                log.warn("Post-login session finalize failed: {}", e.getMessage());
            }
            applySessionRememberMe(subject, rememberMe);
        });
    }

    /**
     * 验证码/第三方等已验证身份后的信任登录：走 {@link SuperPasswordToken}，不比对用户口令哈希，也不依赖 SUPER_PASSWORD 配置。
     */
    public void loginTrusted(String username, boolean rememberMe, String way, String reason, HttpServletRequest request) {
        if (StringUtils.isBlank(username)) {
            throw new IllegalArgumentException("账号不能为空");
        }
        final String account = username.trim();
        SysUserEntity entity = getUser(account);
        if (null != entity) {
            userLoginLogService.login(entity.getUuid(), account, true, way, reason, request);
        }
        CrudGuard.force(() -> {
            Subject subject = ShiroUtils.getSubject();
            SuperPasswordToken token = new SuperPasswordToken(account);
            token.setRememberMe(rememberMe);
            subject.login(token);
            safeRegenerateSession(subject);
            try {
                SysUserEntity current = ShiroUtils.getUserEntity();
                if (current != null && StringUtils.isNotBlank(current.getUuid())) {
                    shiroSessionService.clearForceLogout(current.getUuid());
                }
            } catch (Exception e) {
                log.warn("Post-trusted-login finalize failed: {}", e.getMessage());
            }
            applySessionRememberMe(subject, rememberMe);
        });
    }

    private void safeRegenerateSession(Subject subject) {
        try {
            SessionFixationSupport.regenerate(subject);
        } catch (Exception e) {
            log.warn("Session fixation regenerate failed after auth success: {}", e.getMessage());
        }
    }

    /**
     * 仅当：非超级密码登录、Token 非 {@link SuperPasswordToken}、开关开启、
     * 且「用户提交明文」对 DB 中旧 SHA 二次校验通过时，CAS 原子写入 PBKDF2。
     * <p>
     * CAS 未命中（他线程已升级）时仍以库为准对齐 Subject，并集群失效进程缓存。
     */
    private void maybeUpgradeLegacyPasswordAfterUserLogin(SysUserEntity principal,
                                                          String userSubmittedPassword,
                                                          boolean usedSuperPassword,
                                                          UsernamePasswordToken loginToken) {
        if (!sysConfigService.isPasswordUpgradeOnLogin() || usedSuperPassword) {
            return;
        }
        if (loginToken instanceof SuperPasswordToken) {
            return;
        }
        if (StringUtils.isBlank(userSubmittedPassword) || principal == null || StringUtils.isBlank(principal.getUuid())) {
            return;
        }
        // 必须用登录瞬间提交的明文；禁止从 Session/Principal 其它字段取「密码」
        SysUserEntity fresh = baseMapper.selectOne(new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getUuid, principal.getUuid()));
        if (fresh == null) {
            return;
        }
        String beforePwd = principal.getPassword();
        String beforeSalt = fresh.getSalt();
        boolean upgraded = LegacyPasswordUpgradeSupport.tryUpgradeAtomically(
                principal.getUuid(), userSubmittedPassword, fresh, baseMapper);
        // CAS 失败时 fresh 可能仍是旧行视图：再读库，保证 Subject 与权威存储一致
        SysUserEntity store = upgraded ? fresh : baseMapper.getByUuid(principal.getUuid());
        if (store == null) {
            return;
        }
        if (upgraded) {
            recordPasswordChange(principal.getUuid(), PasswordChangeLogService.ACTION_UPGRADE,
                    PasswordChangeLogService.CHANNEL_SYSTEM,
                    beforePwd, beforeSalt, true, "legacy SHA to PBKDF2");
        }
        if (!Objects.equals(principal.getPassword(), store.getPassword())) {
            principal.setPassword(store.getPassword());
        }
        if (upgraded || !Objects.equals(beforePwd, store.getPassword())) {
            invalidateUserCacheCluster(store);
            persistSessionAfterPrincipalPasswordChange();
        } else if (!Objects.equals(beforePwd, principal.getPassword())) {
            persistSessionAfterPrincipalPasswordChange();
        }
    }

    /**
     * 以 DB 为准对齐 Session 主体 password；惰性升级差异同步，真改密则 logout。
     * <p>
     * 稳态快路径：本机 cache 与 Session 均为同一 {@code pbkdf2$} 时不读库。
     *
     * @return true 会话仍有效（含已同步）；false 已强制退出
     */
    public boolean alignSessionPasswordWithStore(SysUserEntity sessionPrincipal) {
        if (sessionPrincipal == null || StringUtils.isBlank(sessionPrincipal.getUuid())) {
            return true;
        }
        String uuid = sessionPrincipal.getUuid().trim();
        String sessionPwd = sessionPrincipal.getPassword();
        SysUserEntity cached = cache.get(uuid);
        if (cached != null
                && Objects.equals(sessionPwd, cached.getPassword())
                && PasswordHashSupport.isPbkdf2(sessionPwd)) {
            return true;
        }
        SysUserEntity store;
        try {
            store = baseMapper.getByUuid(uuid);
        } catch (Exception e) {
            log.warn("Session password align: DB read failed uuid={} err={}", uuid, e.getMessage());
            return true;
        }
        if (store == null) {
            ShiroUtils.logout();
            return false;
        }
        String storePwd = store.getPassword();
        SessionPasswordAlignSupport.Result result = SessionPasswordAlignSupport.classify(sessionPwd, storePwd);
        if (result == SessionPasswordAlignSupport.Result.MATCH) {
            if (cached != null && !Objects.equals(cached.getPassword(), storePwd)) {
                clearUserCacheKeys(store, uuid);
            }
            return true;
        }
        if (result == SessionPasswordAlignSupport.Result.SYNC_UPGRADE) {
            sessionPrincipal.setPassword(storePwd);
            clearUserCacheKeys(store, uuid);
            persistSessionAfterPrincipalPasswordChange();
            if (log.isDebugEnabled()) {
                log.debug("Session password out of sync with store (lazy upgrade); Subject synced uuid={}", uuid);
            }
            return true;
        }
        ShiroUtils.logout();
        return false;
    }

    /**
     * Principal.password 就地修改后立即回写 Session，避免 Redis 反序列化旧哈希。
     */
    private void persistSessionAfterPrincipalPasswordChange() {
        try {
            Subject subject = ShiroUtils.getSubject();
            if (subject == null) {
                return;
            }
            Session session = subject.getSession(false);
            if (session == null) {
                return;
            }
            if (redisShiroSessionDAO != null) {
                redisShiroSessionDAO.forcePersist(session);
            } else {
                session.touch();
            }
        } catch (Exception e) {
            log.debug("Failed to persist Session after password align: {}", e.getMessage());
        }
    }

    public void login(String username, String password, boolean rememberMe, boolean allow, String way, String reason, HttpServletRequest request) {
        SysUserEntity entity = getUser(username);
        if (null != entity)
            userLoginLogService.login(entity.getUuid(), username, allow, way, reason, request);
        login(username, password, rememberMe);
    }

    /**
     * 标记已实名：写 {@code sys_user.verify=1} 并全集群失效进程内用户 cache。
     * 刷脸 SUCCESS / 自愈等业务落已实名的唯一入口（无证号时仅 verify）。
     */
    public void verified(String uuid) {
        verified(uuid, null);
    }

    /**
     * 已实名：{@code verify=1}；有证号则规范化写入 {@code id_card}。
     * 首次变为已实名时写 {@code verify_time=now}；已是已实名则保留原 {@code verify_time}（间隔门禁锚点）。
     */
    public void verified(String uuid, String idCard) {
        if (StringUtils.isBlank(uuid)) {
            return;
        }
        String u = uuid.trim();
        String card = IDCard.normalizeForStore(idCard);
        Integer prevVerify = null;
        Date prevVerifyTime = null;
        SysUserEntity prev = null;
        try {
            prev = baseMapper.getByUuid(u);
            if (prev != null) {
                prevVerify = prev.getVerify();
                prevVerifyTime = prev.getVerifyTime();
                if (card == null && StringUtils.isNotBlank(prev.getIdCard())) {
                    card = IDCard.normalizeForStore(prev.getIdCard());
                }
            }
        } catch (Exception e) {
            log.warn("读 verify 边沿失败:uuid={}, err={}", u, e.getMessage());
        }
        boolean firstVerified = !Objects.equals(prevVerify, 1);
        Date verifyTime = firstVerified || prevVerifyTime == null ? new Date() : prevVerifyTime;
        if (card != null) {
            baseMapper.verifiedWithIdCard(u, card, verifyTime);
        } else if (firstVerified || prevVerifyTime == null) {
            baseMapper.verifiedSetTime(u, verifyTime);
        } else {
            baseMapper.verify(u, 1);
        }
        invalidateUserCacheCluster(u);
        if (firstVerified) {
            publishUserVerifyChanged(u, 1, prevVerify);
        }
    }

    /**
     * 写 {@code sys_user.verify} 并全集群失效进程内用户 cache（含撤销实名 verify=0）。
     * 禁止旁路 {@code updateById}/SQL 改 verify 却不清 cache。
     * verify 边沿变更时额外广播 {@link #CACHE_VERIFY_CHANGED_CHANNEL}（供多端 Audit）。
     */
    public void setVerifyAndInvalidate(String uuid, int verify) {
        if (StringUtils.isBlank(uuid)) {
            return;
        }
        String u = uuid.trim();
        Integer prevVerify = null;
        try {
            SysUserEntity prev = baseMapper.getByUuid(u);
            if (prev != null) {
                prevVerify = prev.getVerify();
            }
        } catch (Exception e) {
            log.warn("读 verify 边沿失败:uuid={}, err={}", u, e.getMessage());
        }
        baseMapper.verify(u, verify);
        invalidateUserCacheCluster(u);
        if (!Objects.equals(prevVerify, verify)) {
            publishUserVerifyChanged(u, verify, prevVerify);
        }
    }

    public List<SysUserEntity> listActiveByIdCard(String idCard) {
        String card = IDCard.normalizeForStore(idCard);
        if (card == null) {
            return Collections.emptyList();
        }
        List<SysUserEntity> list = baseMapper.listByIdCard(card);
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        List<SysUserEntity> out = new ArrayList<>(list.size());
        for (SysUserEntity e : list) {
            out.add(dynamicReplaceIconHost(e));
        }
        return out;
    }

    /**
     * 同证活跃账号是否存在 {@code banned=1}（直查库）。
     */
    public boolean isIdCardBanned(String idCard) {
        String card = IDCard.normalizeForStore(idCard);
        if (card == null) {
            return false;
        }
        return baseMapper.countBannedByIdCard(card) > 0;
    }

    /**
     * 用户是否永久封禁（直查库，不读进程内 cache）。
     */
    public boolean isUserBanned(String uuid) {
        if (StringUtils.isBlank(uuid)) {
            return false;
        }
        SysUserEntity user = baseMapper.getByUuid(uuid.trim());
        return user != null && user.getBanned() == 1;
    }

    /**
     * 按登录键（uuid/手机/邮箱/证号等）解析用户后查是否 banned（直查库）。
     */
    public boolean isAccountBanned(String account) {
        if (StringUtils.isBlank(account)) {
            return false;
        }
        SysUserEntity user = getUser(account.trim());
        if (user == null || StringUtils.isBlank(user.getUuid())) {
            return false;
        }
        return isUserBanned(user.getUuid());
    }

    public void assertUserNotBanned(String uuid) throws Exception {
        if (isUserBanned(uuid)) {
            throw new ResponseException("该账号已被永久禁用，无法使用");
        }
    }

    public void assertAccountNotBanned(String account) throws Exception {
        if (isAccountBanned(account)) {
            throw new ResponseException("该账号已被永久禁用，无法使用");
        }
    }

    /**
     * 同证已实名账号中最大的 {@code verify_time}（可排除当前 uuid）；无则 null。
     * 无 {@code verify_time} 时回退 {@code update_time}/{@code create_time}。
     */
    public Date getLatestVerifyTimeByIdCard(String idCard, String excludeUuid) {
        String card = IDCard.normalizeForStore(idCard);
        if (card == null) {
            return null;
        }
        String exclude = StringUtils.trimToEmpty(excludeUuid);
        Date last = null;
        for (SysUserEntity e : listActiveByIdCard(card)) {
            if (e.getVerify() != 1) {
                continue;
            }
            if (StringUtils.isNotBlank(exclude) && exclude.equals(e.getUuid())) {
                continue;
            }
            Date t = e.getVerifyTime();
            if (t == null) {
                t = e.getUpdateTime() != null ? e.getUpdateTime() : e.getCreateTime();
            }
            if (t != null && (last == null || t.after(last))) {
                last = t;
            }
        }
        return last;
    }

    /**
     * 实名门禁：同证封禁拒；{@code intervalDays>0} 时校验距上一账号实名间隔。
     *
     * @param excludeUuid  当前申请实名的账号（可空）
     * @param intervalDays 间隔天数，0 表示不校验间隔
     */
    public void assertIdCardCertifyAllowed(String idCard, String excludeUuid, int intervalDays) throws Exception {
        String card = IDCard.normalizeForStore(idCard);
        if (card == null) {
            return;
        }
        if (isIdCardBanned(card)) {
            throw new ResponseException("该证件已被永久禁止认证");
        }
        if (intervalDays <= 0) {
            return;
        }
        Date last = getLatestVerifyTimeByIdCard(card, excludeUuid);
        if (last == null) {
            return;
        }
        long needMs = intervalDays * 24L * 60L * 60L * 1000L;
        if (System.currentTimeMillis() - last.getTime() < needMs) {
            throw new ResponseException("距上一账号实名不足" + intervalDays + "天，请稍后再试");
        }
    }

    /**
     * 写封禁标记并失效用户 cache。
     * {@code banned=true} 且用户已有证号时，同证其它活跃账号一并封禁。
     * 解封仅当前 uuid。
     */
    public void setBannedAndInvalidate(String uuid, boolean banned) {
        if (StringUtils.isBlank(uuid)) {
            return;
        }
        String u = uuid.trim();
        SysUserEntity user = baseMapper.getForDelete(u);
        if (user == null) {
            return;
        }
        int flag = banned ? 1 : 0;
        baseMapper.updateBanned(u, flag);
        user.setBanned(flag);
        invalidateUserCacheCluster(user);
        if (!banned) {
            return;
        }
        String card = IDCard.normalizeForStore(user.getIdCard());
        if (card == null) {
            return;
        }
        for (SysUserEntity other : listActiveByIdCard(card)) {
            if (other == null || StringUtils.isBlank(other.getUuid()) || u.equals(other.getUuid())) {
                continue;
            }
            if (other.getBanned() == 1) {
                continue;
            }
            baseMapper.updateBanned(other.getUuid(), 1);
            other.setBanned(1);
            invalidateUserCacheCluster(other);
        }
    }

    /**
     * 本机按别名清 cache + Pub/Sub {@link #CACHE_INVALIDATE_CHANNEL}（不写库）。
     */
    public void invalidateUserCacheCluster(String uuid) {
        if (StringUtils.isBlank(uuid)) {
            return;
        }
        String u = uuid.trim();
        SysUserEntity snap = null;
        try {
            snap = baseMapper.getForDelete(u);
        } catch (Exception e) {
            log.warn("失效缓存读用户失败:uuid={}, err={}", u, e.getMessage());
        }
        clearUserCacheKeys(snap, u);
        publishUserCacheInvalidate(u);
    }

    /**
     * 已知实体时失效：避免再查库，并清全部别名 key。
     */
    public void invalidateUserCacheCluster(SysUserEntity entity) {
        if (entity == null || StringUtils.isBlank(entity.getUuid())) {
            return;
        }
        String u = entity.getUuid().trim();
        clearUserCacheKeys(entity, u);
        publishUserCacheInvalidate(u);
    }

    @PostConstruct
    public void subscribeUserCacheInvalidate() {
        trySubscribeUserCacheInvalidate();
    }

    private void publishUserCacheInvalidate(String uuid) {
        if (redisListenerService == null || StringUtils.isBlank(uuid)) {
            return;
        }
        try {
            Map<String, String> payload = new HashMap<>(2);
            payload.put("u", uuid.trim());
            redisListenerService.publish(CACHE_INVALIDATE_CHANNEL, payload);
        } catch (Exception e) {
            log.warn("实名缓存集群广播失败:uuid={}, err={}", uuid, e.getMessage());
        }
    }

    /**
     * verify 边沿：{@code v}=新值，{@code p}=旧值（可空）。IM 订阅后下发 realNameVerified/Cleared。
     */
    private void publishUserVerifyChanged(String uuid, int verify, Integer prevVerify) {
        if (redisListenerService == null || StringUtils.isBlank(uuid)) {
            return;
        }
        try {
            Map<String, Object> payload = new HashMap<>(4);
            payload.put("u", uuid.trim());
            payload.put("v", verify);
            if (prevVerify != null) {
                payload.put("p", prevVerify);
            }
            redisListenerService.publish(CACHE_VERIFY_CHANGED_CHANNEL, payload);
        } catch (Exception e) {
            log.warn("实名边沿广播失败:uuid={}, verify={}, err={}", uuid, verify, e.getMessage());
        }
    }

    private synchronized void trySubscribeUserCacheInvalidate() {
        if (userCacheSubscribed || redisListenerService == null) {
            return;
        }
        MessageHandler handler = (channel, body) -> dispatchUserCacheInvalidate(body);
        boolean ok = redisListenerService.subscribe(CACHE_INVALIDATE_CHANNEL, handler);
        if (ok) {
            userCacheSubscribed = true;
            if (log.isDebugEnabled()) {
                log.debug("已订阅用户缓存失效频道:{}", CACHE_INVALIDATE_CHANNEL);
            }
        }
    }

    void dispatchUserCacheInvalidate(String body) {
        if (StringUtils.isBlank(body)) {
            return;
        }
        try {
            String user = parseInvalidateUser(body);
            if (StringUtils.isBlank(user)) {
                return;
            }
            String u = user.trim();
            SysUserEntity snap = null;
            try {
                snap = baseMapper.getForDelete(u);
            } catch (Exception ignored) {
            }
            clearUserCacheKeys(snap, u);
        } catch (Exception e) {
            log.warn("用户缓存失效消息处理失败:body={}, err={}", body, e.getMessage());
        }
    }

    /**
     * Gson 可空；兜底解析 {@code "u":"..."}。
     */
    private String parseInvalidateUser(String body) {
        try {
            if (gson != null) {
                JsonObject o = gson.fromJson(body, JsonObject.class);
                if (o != null && o.has("u") && !o.get("u").isJsonNull()) {
                    return o.get("u").getAsString();
                }
            }
        } catch (Exception ignored) {
            // fall through
        }
        int i = body.indexOf("\"u\"");
        if (i < 0) {
            return null;
        }
        int colon = body.indexOf(':', i);
        int q1 = body.indexOf('"', colon + 1);
        int q2 = q1 >= 0 ? body.indexOf('"', q1 + 1) : -1;
        if (q1 >= 0 && q2 > q1) {
            return body.substring(q1 + 1, q2);
        }
        return null;
    }

    /** Token 登录；默认 SessionFixation 换发。RP inbound 由 {@link cn.org.autumn.modules.sys.shiro.SessionFixationSupport#runWithoutRegeneration} 抑制。 */
    public void login(AuthenticationToken token) {
        Subject subject = ShiroUtils.getSubject();
        if (!subject.isAuthenticated()) {
            subject.login(token);
            safeRegenerateSession(subject);
        }
        boolean rememberMe = token instanceof RememberMeAuthenticationToken
                && ((RememberMeAuthenticationToken) token).isRememberMe();
        applySessionRememberMe(subject, rememberMe);
    }

    private void applySessionRememberMe(Subject subject, boolean rememberMe) {
        if (subject == null) {
            return;
        }
        try {
            Session session = subject.getSession(false);
            if (session == null) {
                return;
            }
            if (redisShiroSessionDAO != null) {
                redisShiroSessionDAO.refreshAfterLogin(session, rememberMe);
            } else {
                ShiroSessionTimeouts.applyRememberMe(session, rememberMe);
            }
        } catch (Exception e) {
            log.debug("Failed to apply RememberMe timeout after login: {}", e.getMessage());
        }
    }

    public SysUserEntity setParent(SysUserEntity sysUserEntity) {
        if (null != sysUserEntity && null == sysUserEntity.getParent() && StringUtils.isNotEmpty(sysUserEntity.getParentUuid())) {
            SysUserEntity parent = getByUuid(sysUserEntity.getParentUuid());
            sysUserEntity.setParent(parent);
        }
        return sysUserEntity;
    }

    public void copy(SysUserEntity sysUserEntity) {
        if (null != sysUserEntity && StringUtils.isNotEmpty(sysUserEntity.getUuid())) {
            sync.put(sysUserEntity.getUuid(), sysUserEntity);
        }
    }

    private boolean checkNeedUpdate(SysUserEntity sysUserEntity) {
        Integer integer = hashUser.get(sysUserEntity.getUuid());
        return null == integer || integer != sysUserEntity.hashCode();
    }

    public void sync() {
        if (null != sync && !sync.isEmpty()) {
            Iterator<Map.Entry<String, SysUserEntity>> iterator = sync.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<String, SysUserEntity> entity = iterator.next();
                SysUserEntity sysUserEntity = entity.getValue();
                if (!checkNeedUpdate(sysUserEntity))
                    continue;
                SysUserEntity ex = getByUuid(sysUserEntity.getUuid());
                try {
                    if (null == ex || ex.hashCode() != sysUserEntity.hashCode()) {
                        if (null != ex) {
                            sysUserEntity.setDeptKey(ex.getDeptKey());
                            sysUserEntity.setUserId(ex.getUserId());
                            // Session 主体 password/salt 非权威源：禁止用旧 Session 哈希覆盖库中口令（含 SHA→PBKDF2 升级后）
                            sysUserEntity.setPassword(ex.getPassword());
                            sysUserEntity.setSalt(ex.getSalt());
                            updateById(sysUserEntity);
                        } else {
                            SysUserEntity username = getUsername(sysUserEntity.getUsername());
                            if (null != username)
                                continue;
                            // 设定缺省的部门ID
                            String dk = sysConfigService.getDefaultDepartKey();
                            SysDeptEntity sysDeptEntity = sysDeptService.getByDeptKey(dk);
                            if (null != sysDeptEntity) {
                                sysUserEntity.setDeptKey(sysDeptEntity.getDeptKey());
                            }
                            if (uuidNamespaceService.existsInRobot(sysUserEntity.getUuid()) || uuidNamespaceService.existsInGuest(sysUserEntity.getUuid())) {
                                log.warn("用户同步跳过uuid，已被机器人或临时用户占用: {}", sysUserEntity.getUuid());
                                continue;
                            }
                            sysUserEntity.setUserId(null);
                            save(sysUserEntity);
                            // 设定缺省的角色
                            sysUserRoleService.saveOrUpdate(sysUserEntity.getUuid(), sysConfigService.getDefaultRoleKeys());
                        }
                    }
                } catch (Exception e) {
                    log.debug("User Synchronize Error, User uuid:" + sysUserEntity.getUuid() + ", Msg:" + e.getMessage());
                }
                hashUser.put(sysUserEntity.getUuid(), sysUserEntity.hashCode());
                iterator.remove();
            }
        }
        // 清理缓存，避免过度消耗内存
        if (hashUser.size() > 10000) {
            hashUser.clear();
        }
    }

    //注销账号，账号归档，用户不可恢复，保留最后数据，超过一定时间后，执行物理删除
    public void cancel(String uuid, String reason) throws Exception {
        String key = "user:cancel:" + uuid;
        RedissonClient redissonClient = redissonClientProvider.getIfAvailable();
        RLock lock = null;
        boolean hold = false;
        if (redissonClient != null) {
            lock = redissonClient.getLock(key);
            try {
                hold = lock.tryLock(5, 120, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw e;
            } catch (Exception e) {
                log.warn("注销账号分布式锁不可用，单机执行: {}", e.getMessage());
            }
        }
        try {
            SysUserEntity entity = getByUuid(uuid);
            if (null == entity || entity.getStatus() == -1)
                return;
            String previousHash = entity.getPassword();
            String previousSalt = entity.getSalt();
            accountFactory.canceling(entity);
            entity.setStatus(-1);
            entity.setPassword("");
            entity.setSalt("");
            entity.setIcon("");
            entity.setIconMd5("");
            entity.setOpenId("");
            entity.setUnionId("");
            entity.setDeptKey("");
            entity.setReason(reason);
            String prefix = "del-";
            if (StringUtils.isNotBlank(entity.getUsername())) {
                entity.setUsername(prefix + entity.getUsername());
            }
            if (StringUtils.isNotBlank(entity.getEmail())) {
                entity.setEmail(prefix + entity.getEmail());
            }
            if (StringUtils.isNotBlank(entity.getMobile())) {
                entity.setMobile(prefix + entity.getMobile());
            }
            if (StringUtils.isNotBlank(entity.getQq())) {
                entity.setQq(prefix + entity.getQq());
            }
            if (StringUtils.isNotBlank(entity.getWeixin())) {
                entity.setWeixin(prefix + entity.getWeixin());
            }
            if (StringUtils.isNotBlank(entity.getAlipay())) {
                entity.setAlipay(prefix + entity.getAlipay());
            }
            if (StringUtils.isNotBlank(entity.getIdCard())) {
                entity.setIdCard(prefix + entity.getIdCard());
            }
            entity.setUpdateTime(new Date());
            boolean updated = updateById(entity);
            if (!updated) {
                return;
            }
            recordPasswordChange(uuid, PasswordChangeLogService.ACTION_CLEAR,
                    PasswordChangeLogService.CHANNEL_SYSTEM,
                    previousHash, previousSalt, true, reason);
            clear(uuid);
            accountFactory.canceled(entity);
        } catch (Exception e) {
            log.error("注销账号:{}", e.getMessage());
            throw e;
        } finally {
            if (lock != null && hold && lock.isHeldByCurrentThread()) {
                try {
                    lock.unlock();
                } catch (Exception ex) {
                    log.debug("释放注销锁: {}", ex.getMessage());
                }
            }
        }
    }

    //彻底删除用户，删除数据记录，无法恢复
    public void remove(String uuid) throws Exception {
        SysUserEntity entity = baseMapper.getForDelete(uuid);
        if (null != entity) {
            accountFactory.removing(entity);
            removeById(entity);
            accountFactory.removed(entity);
        }
    }

    public boolean isSystemAdministrator(SysUserEntity sysUserEntity) {
        return sysUserRoleService.isSystemAdministrator(sysUserEntity);
    }

    private static final int PASSWORD_MIN_LENGTH = 6;
    private static final int PASSWORD_MAX_LENGTH = 64;

    @Transactional(rollbackFor = Exception.class)
    public SysUserEntity registerSelfAccount(String account, String password) {
        if (!sysConfigService.isRegisterEnabled()) {
            throw new IllegalArgumentException("暂未开放注册，请联系管理员");
        }
        return PasswordChangeAuditContext.call(PasswordChangeLogService.CHANNEL_REGISTER, null,
                () -> createSelfServiceAccount(account, password));
    }

    /**
     * 第三方登录接入自动建号：由 OPC 管理员开关控制，不依赖前台自助注册开关。
     */
    @Transactional(rollbackFor = Exception.class)
    public SysUserEntity provisionConnectUser(String account, String password) {
        return PasswordChangeAuditContext.call(PasswordChangeLogService.CHANNEL_OAUTH_PROVISION, null,
                () -> createSelfServiceAccount(account, password));
    }

    private SysUserEntity createSelfServiceAccount(String account, String password) {
        if (StringUtils.isBlank(account) || StringUtils.isBlank(password)) {
            throw new IllegalArgumentException("账号或密码不能为空");
        }
        account = account.trim();
        validatePasswordLength(password);
        validateRegisterAccount(account);
        if (getUser(account) != null) {
            throw new IllegalArgumentException("该账号已被注册");
        }
        SysUserEntity created = new SysUserEntity();
        created.setUuid(uuidNamespaceService.allocate());
        created.setUsername(account);
        created.setPassword(password);
        created.setStatus(1);
        created.setVerify(0);
        created.setRoleKeys(sysConfigService.getDefaultRoleKeys());
        if (Phone.isPhone(account)) {
            created.setMobile(account);
        } else if (Email.isEmail(account)) {
            created.setEmail(account);
        }
        String deptKey = sysConfigService.getDefaultDepartKey();
        if (StringUtils.isNotBlank(deptKey)) {
            SysDeptEntity dept = sysDeptService.getByDeptKey(deptKey);
            if (dept != null) {
                created.setDeptKey(dept.getDeptKey());
            }
        }
        save(created);
        refresh(created);
        created = dynamicReplaceIconHost(created);
        userProfileService.from(created);
        clear(created.getUuid());
        return created;
    }

    public void resetPasswordByAccount(String account, String newPassword) throws Exception {
        if (!sysConfigService.isForgotPasswordEnabled()) {
            throw new IllegalArgumentException("暂未开放密码重置，请联系管理员");
        }
        if (StringUtils.isBlank(account) || StringUtils.isBlank(newPassword)) {
            throw new IllegalArgumentException("账号或密码不能为空");
        }
        account = account.trim();
        validatePasswordLength(newPassword);
        SysUserEntity user = getUser(account);
        if (user == null) {
            throw new IllegalArgumentException("无法完成密码重置");
        }
        final String userUuid = user.getUuid();
        PasswordChangeAuditContext.run(PasswordChangeLogService.CHANNEL_FORGOT, null, () -> {
            try {
                resetPassword(userUuid, newPassword);
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private String resolvePasswordChannel(String fallback) {
        String channel = PasswordChangeAuditContext.channelOrDefault(null);
        if (StringUtils.isNotBlank(channel)) {
            return channel;
        }
        if (StringUtils.isNotBlank(resolvePasswordOperator())) {
            return fallback;
        }
        if (PasswordChangeLogService.CHANNEL_ADMIN.equals(fallback)) {
            return PasswordChangeLogService.CHANNEL_SYSTEM;
        }
        return fallback;
    }

    private String resolvePasswordOperator() {
        String operator = PasswordChangeAuditContext.operatorOrNull();
        if (StringUtils.isNotBlank(operator)) {
            return operator;
        }
        try {
            return ShiroUtils.getUserUuid();
        } catch (Exception e) {
            return null;
        }
    }

    private void recordPasswordChange(String targetUserUuid,
                                      String action,
                                      String channel,
                                      String previousPasswordHash,
                                      String previousSalt,
                                      boolean success,
                                      String remark) {
        if (passwordChangeLogService == null) {
            return;
        }
        passwordChangeLogService.record(targetUserUuid, resolvePasswordOperator(), action, channel,
                previousPasswordHash, previousSalt, success, remark);
    }

    /**
     * 自助改密 / 忘记密码：{@code passwordReuseAllowed=false} 时拒绝当前与最近历史口令。
     * 管理端 {@code updateNoRole}（ADMIN_SET）不受此约束，可由管理员强制设定。
     * 防重用开启时审计服务必须可用（fail-closed）。
     */
    private void assertPasswordReusePolicy(String userUuid, String newPassword,
                                           String currentHash, String currentSalt) {
        if (sysConfigService.isPasswordReuseAllowed()) {
            return;
        }
        if (passwordChangeLogService == null) {
            throw new IllegalStateException("口令防重用已启用但审计服务不可用");
        }
        passwordChangeLogService.assertNotRecentPassword(userUuid, newPassword, currentHash, currentSalt);
    }

    private void validatePasswordLength(String password) {
        if (password.length() < PASSWORD_MIN_LENGTH) {
            throw new IllegalArgumentException("密码长度不能少于" + PASSWORD_MIN_LENGTH + "位");
        }
        if (password.length() > PASSWORD_MAX_LENGTH) {
            throw new IllegalArgumentException("密码长度不能超过" + PASSWORD_MAX_LENGTH + "位");
        }
    }

    private void validateRegisterAccount(String account) {
        if (Phone.isPhone(account) || Email.isEmail(account)) {
            return;
        }
        if (!account.matches("^[a-zA-Z][a-zA-Z0-9_]{3,31}$")) {
            throw new IllegalArgumentException("用户名需以字母开头，4-32位字母、数字或下划线");
        }
    }

    /**
     * 强制用户下线（移除该用户的所有活动会话）
     *
     * @param userUuid 用户UUID
     */
    private void forceUserLogout(String userUuid) {
        try {
            if (shiroSessionService != null && StringUtils.isNotEmpty(userUuid)) {
                int count = shiroSessionService.forceLogoutByUserUuid(userUuid);
                if (log.isDebugEnabled())
                    log.debug("Force logout uuid={} sessionCount={}", userUuid, count);
            }
        } catch (Exception e) {
            log.error("Force logout failed uuid={}", userUuid, e);
        }
    }

    @Override
    public void after() {
        syncAdminUuid();
    }
}
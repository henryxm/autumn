package cn.org.autumn.modules.sys.service;

import cn.org.autumn.crypto.FieldEncryptContext;
import cn.org.autumn.config.GsonConfig;
import cn.org.autumn.database.runtime.WrapperColumns;
import org.springframework.beans.factory.annotation.Value;
import cn.org.autumn.annotation.ConfigField;
import cn.org.autumn.config.JsonTypeConfigRefresher;
import cn.org.autumn.config.JsonTypeConfigRefresher.MergeResult;
import cn.org.autumn.bean.EnvBean;
import cn.org.autumn.cluster.ServiceHandler;
import cn.org.autumn.config.*;
import cn.org.autumn.database.CrudGuard;
import cn.org.autumn.exception.AException;
import cn.org.autumn.model.AccountAuthConfig;
import cn.org.autumn.model.AuthSiteConfig;
import cn.org.autumn.model.AesConfig;
import cn.org.autumn.model.PayCredentialConfig;
import cn.org.autumn.model.ScanLoginConfig;
import cn.org.autumn.model.RobotQuotaConfig;
import cn.org.autumn.model.DistributedLockConfig;
import cn.org.autumn.model.RsaConfig;
import cn.org.autumn.model.SecurityAuthConfig;
import cn.org.autumn.model.SecurityHttpProxyConfig;
import cn.org.autumn.model.SecurityOpsConfig;
import cn.org.autumn.model.SecurityOpsCertConfig;
import cn.org.autumn.model.SecuritySessionConfig;
import cn.org.autumn.model.SitePortalConfig;
import cn.org.autumn.modules.job.task.LoopJob;
import cn.org.autumn.modules.lan.service.Language;
import cn.org.autumn.modules.oss.cloud.CloudStorageConfig;
import cn.org.autumn.modules.sys.dao.SysConfigDao;
import cn.org.autumn.modules.sys.entity.JsonConfigRefreshResult;
import cn.org.autumn.modules.sys.entity.LoadingTheme;
import cn.org.autumn.modules.sys.entity.SysConfigEntity;
import cn.org.autumn.modules.sys.entity.SystemUpgrade;
import cn.org.autumn.handler.MessageHandler;
import cn.org.autumn.modules.sys.redis.SysConfigRedis;
import cn.org.autumn.modules.sys.shiro.HostSessionCookieSupport;
import cn.org.autumn.modules.sys.shiro.ShiroSessionTimeouts;
import cn.org.autumn.service.RedisListenerService;
import cn.org.autumn.site.ConfigFactory;
import cn.org.autumn.site.DomainFactory;
import cn.org.autumn.site.HostFactory;
import cn.org.autumn.site.InitFactory;
import cn.org.autumn.table.SysConfigSchemaGate;
import cn.org.autumn.base.EncryptModuleService;
import cn.org.autumn.utils.*;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.google.gson.JsonObject;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.session.mgt.SessionManager;
import org.apache.shiro.web.servlet.Cookie;
import org.apache.shiro.web.session.mgt.DefaultWebSessionManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.net.URI;
import java.util.*;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.core.env.Environment;

@Slf4j
@Service
@DependsOn("tableInit")
public class SysConfigService extends EncryptModuleService<SysConfigDao, SysConfigEntity> implements LoopJob.FiveMinute, LoopJob.OneMinute, HostFactory.Host, InitFactory.Init, InitFactory.ConfigFlush, InitFactory.After, CategoryHandler, DomainHandler, ClearHandler {

    public static final String string_type = InputType.StringType.getValue();
    public static final String boolean_type = InputType.BooleanType.getValue();
    public static final String number_type = InputType.NumberType.getValue();
    public static final String json_type = InputType.JsonType.getValue();
    public static final String array_type = InputType.ArrayType.getValue();
    public static final String selection_type = InputType.SelectionType.getValue();
    public static final String config = "sys_config";
    public static final String loadingConfig = "sys_loading_config";

    public static final String CLOUD_STORAGE_CONFIG_KEY = "CLOUD_STORAGE_CONFIG_KEY";
    public static final String SUPER_PASSWORD = "SUPER_PASSWORD";
    public static final String MENU_WITH_SPM = "MENU_WITH_SPM";
    public static final String LOGGER_LEVEL = "LOGGER_LEVEL";
    public static final String DEBUG_MODE = "DEBUG_MODE";
    public static final String LOGIN_AUTHENTICATION = "LOGIN_AUTHENTICATION";
    public static final String TOKEN_GENERATE_STRATEGY = "TOKEN_GENERATE_STRATEGY";
    public static final String SITE_DOMAIN = "SITE_DOMAIN";
    public static final String BIND_DOMAIN = "BIND_DOMAIN";
    public static final String SITE_SSL = "SITE_SSL";
    public static final String CLUSTER_ROOT_DOMAIN = "CLUSTER_ROOT_DOMAIN";
    public static final String USER_DEFAULT_DEPART_KEY = "USER_DEFAULT_DEPART_KEY";
    public static final String USER_DEFAULT_ROLE_KEYS = "USER_DEFAULT_ROLE_KEYS";
    public static final String UPDATE_MENU_ON_INIT = "UPDATE_MENU_ON_INIT";
    public static final String UPDATE_LANGUAGE_ON_INIT = "UPDATE_LANGUAGE_ON_INIT";
    public static final String CLUSTER_NAMESPACE = "CLUSTER_NAMESPACE";
    public static final String NONE_SUFFIX_VIEW = "NONE_SUFFIX_VIEW";
    public static final String SYSTEM_UPGRADE = "SYSTEM_UPGRADE";
    public static final String LOADING_THEME = "LOADING_THEME";
    public static final String DISTRIBUTED_LOCK_CONFIG = DistributedLockConfig.CONFIG_KEY;
    public static final String RSA_CONFIG = "RSA_CONFIG";
    public static final String AES_CONFIG = "AES_CONFIG";
    public static final String ROBOT_QUOTA_CONFIG = RobotQuotaConfig.CONFIG_KEY;
    public static final String PAY_CREDENTIAL_CONFIG = PayCredentialConfig.CONFIG_KEY;
    public static final String QRC_CONFIG = ScanLoginConfig.CONFIG_KEY;
    public static final String ACCOUNT_AUTH_CONFIG = AccountAuthConfig.CONFIG_KEY;
    public static final String SITE_PORTAL_CONFIG = SitePortalConfig.CONFIG_KEY;
    public static final String AUTH_SITE_CONFIG = AuthSiteConfig.CONFIG_KEY;
    public static final String SECURITY_AUTH_CONFIG = SecurityAuthConfig.CONFIG_KEY;
    public static final String SECURITY_HTTP_PROXY_CONFIG = SecurityHttpProxyConfig.CONFIG_KEY;
    public static final String SECURITY_OPS_CONFIG = SecurityOpsConfig.CONFIG_KEY;
    public static final String SECURITY_OPS_CERT_CONFIG = SecurityOpsCertConfig.CONFIG_KEY;
    public static final String SECURITY_SESSION_CONFIG = SecuritySessionConfig.CONFIG_KEY;
    public static final String Localhost = "localhost";
    public static final String config_lang_prefix = "config_lang_string_";
    /**
     * 集群 SysConfig 本机 map 失效频道；payload {@code {"k":"PARAM_KEY"}}。
     * 写端在 {@link #update}/{@link #updateValueByKey}/{@link #save} 后广播，他机丢弃脏 map 再回源 Redis/DB。
     */
    public static final String CACHE_INVALIDATE_CHANNEL = "sys:config:cache:invalidate";
    private static final String NULL = null;
    private static SessionManager sessionManager;
    @Autowired
    protected Language language;
    @Autowired
    @Lazy
    SysCategoryService sysCategoryService;
    @Autowired
    EnvBean envBean;
    @Autowired
    ConfigFactory configFactory;

    @Autowired
    AsyncTaskExecutor asyncTaskExecutor;

    @Autowired(required = false)
    private StringRedisTemplate stringRedisTemplate;

    @Value("${autumn.redis.open:false}")
    private boolean redisOpen;

    @Autowired(required = false)
    private Environment environment;

    @Autowired
    DomainFactory domainFactory;
    List<String[]> lang = new ArrayList<>();
    @Autowired
    @Lazy
    private SysConfigRedis sysConfigRedis;
    @Autowired
    @Lazy
    private SysLogService sysLogService;

    @Autowired(required = false)
    @Lazy
    private CrudGuardService crudGuardService;

    @Autowired(required = false)
    private RedisListenerService redisListenerService;

    @Autowired(required = false)
    private SysConfigSchemaGate schemaGate;

    private CloudStorageConfig cloudStorageConfig = null;
    private Map<String, SysConfigEntity> map = new ConcurrentHashMap<>();
    /** 本机 JSON 解析缓存：key = paramKey + '#' + className；失效与 map 同步 */
    private final Map<String, Object> jsonObjectCache = new ConcurrentHashMap<>();
    /** 建表完成前入队的 put 种子，{@link #init()} flush */
    private final List<String[][]> pendingPuts = Collections.synchronizedList(new ArrayList<>());
    private String lastLoggerLevel = null;
    private String namespace = null;
    private volatile boolean configCacheSubscribed = false;

    /**
     * SECURITY_OPS_CONFIG 门禁 L0：本机 volatile 快照 + 布尔位；失效与 {@link #invalidateLocalCache} 同步。
     * 热路径读布尔勿经 Redis/DB；调用方勿原地 mutate {@link #getSecurityOpsConfig()} 返回值。
     */
    private final Object opsGateLock = new Object();
    private final AtomicLong opsGateEpoch = new AtomicLong();
    private volatile long opsGateInstalledEpoch = -1L;
    private volatile SecurityOpsConfig opsGateSnapshot;
    private volatile boolean gateAdminIpEnable;
    private volatile boolean gateBeanExecuteEnabled;
    private volatile boolean gateWebShellEnabled;

    /** 启动期「密文但密钥未就绪」按 key 只告警一次，避免 Shiro 多 Bean 刷屏 */
    private final Set<String> cipherKeyNotReadyWarned = ConcurrentHashMap.newKeySet();

    @Order(-1000)
    public void init() {
        clear();
        flushPendingPuts();
        put(getConfigItems());
        updateCookieDomain();
        language.put(getLanguageItems(), getLanguageList());
        markBootstrappedIfSettled();
    }

    /**
     * Init 相位末尾再刷 pending（其它 Init 可能再次 defer）；再尝试标记 bootstrapped。
     */
    @Order(Ordered.LOWEST_PRECEDENCE)
    @Override
    public void flushDeferredConfig() {
        flushPendingPuts();
        markBootstrappedIfSettled();
    }

    /** 注解建表是否已标记就绪；无 Gate Bean 时视为就绪（单测）。 */
    boolean isSchemaReady() {
        return schemaGate == null || schemaGate.isSchemaReady();
    }

    /** 首次成功访问 sys_config 时补标 schemaReady（兼容外部 DDL / 门禁未置位）。 */
    private void noteSchemaUsable() {
        if (schemaGate != null && !schemaGate.isSchemaReady()) {
            schemaGate.markSchemaReady();
        }
    }

    private void markBootstrappedIfSettled() {
        if (schemaGate == null) {
            return;
        }
        if (!pendingPuts.isEmpty()) {
            log.warn("SysConfig bootstrap deferred: pendingPuts={} (schemaReady={})", pendingPuts.size(), schemaGate.isSchemaReady());
            return;
        }
        if (schemaGate.isSchemaReady()) {
            schemaGate.markConfigBootstrapped();
        }
    }

    void flushPendingPuts() {
        List<String[][]> drained;
        synchronized (pendingPuts) {
            if (pendingPuts.isEmpty()) {
                return;
            }
            drained = new ArrayList<>(pendingPuts);
            pendingPuts.clear();
        }
        for (String[][] mapping : drained) {
            putNow(mapping);
        }
    }

    private void deferPut(String[][] mapping, String reason) {
        if (mapping == null || mapping.length == 0) {
            return;
        }
        pendingPuts.add(copyMapping(mapping));
        String first = mapping[0] != null && mapping[0].length > 0 ? mapping[0][0] : "";
        log.debug("SysConfig put deferred ({}) firstKey={} rows={}", reason, first, mapping.length);
    }

    private static String[][] copyMapping(String[][] mapping) {
        String[][] copy = new String[mapping.length][];
        for (int i = 0; i < mapping.length; i++) {
            copy[i] = mapping[i] == null ? null : Arrays.copyOf(mapping[i], mapping[i].length);
        }
        return copy;
    }

    @SuppressWarnings("RedundantArrayCreation")
    @Override
    public void after() {
        language.put(false, new Object[]{lang, getLanguageList()});
        lang.clear();
    }

    public List<String[]> getLanguageList() {
        return null;
    }

    /** SysConfig 菜单由 SysMenuService 统一维护，禁止 ModuleService 自动生成。 */
    @Override
    public String[][] getMenuItems() {
        return null;
    }

    @Override
    protected String[][] getMenuItemsInternal() {
        return null;
    }

    @Override
    protected List<String[]> getLanguageItemsInternal() {
        return null;
    }

    @Override
    public void onOneMinute() {
        // 不再全清本地 map，避免每分钟 Redis JDK 反序列化风暴；配置变更走 update/delete 精确失效
        domainFactory.clear();
    }

    public void clear() {
        if (!redisOpen || stringRedisTemplate == null)
            return;
        try {
            String configKey = RedisKeys.getConfigPrefix(getNameSpace());
            ScanOptions options = ScanOptions.scanOptions().match(configKey + "*").count(200).build();
            List<String> batch = new ArrayList<>(100);
            try (Cursor<String> cursor = stringRedisTemplate.scan(options)) {
                while (cursor.hasNext()) {
                    batch.add(cursor.next());
                    if (batch.size() >= 100) {
                        stringRedisTemplate.delete(batch);
                        batch.clear();
                    }
                }
            }
            if (!batch.isEmpty()) {
                stringRedisTemplate.delete(batch);
            }
        } catch (Exception e) {
            log.debug("Redis clear failed: {}", e.getMessage());
        }
    }

    public String getClientId() {
        String clientId = getOauth2LoginClientId();
        if (StringUtils.isBlank(clientId))
            clientId = envBean.getClientId();
        if (StringUtils.isBlank(clientId))
            clientId = getSiteDomain();
        return clientId;
    }

    public String getClientSecret() {
        String secret = envBean.getClientSecret();
        if (StringUtils.isBlank(secret)) {
            secret = Uuid.uuid();
            envBean.setClientSecret(secret);
        }
        return secret;
    }

    public String[][] getCategoryItems() {
        return new String[][]{
                {config, "1"},
                {loadingConfig, "1"},
                {SystemUpgrade.config, "1"},
                // 四组安全 JSON 共用分类 security_hardening_config
                {SecurityAuthConfig.config, "1"},
        };
    }

    public String[][] getLanguageItems() {
        return new String[][]{
                {categoryName(config), "系统配置", "System Configuration"},
                {categoryDescription(config), "配置系统的各项参数和设置", "Configure system parameters and settings"},
                {categoryName(loadingConfig), "加载页主题", "Loading Theme"},
                {categoryDescription(loadingConfig), "配置加载页的品牌、主色和图标", "Configure loading page brand, accent color and logo"},
                {configName(CLOUD_STORAGE_CONFIG_KEY), "云存储配置", "Cloud Storage Configuration"},
                {configDescription(CLOUD_STORAGE_CONFIG_KEY), "云存储配置", "Cloud Storage Configuration"},
                {configName(SUPER_PASSWORD), "超级密码", "Super Password"},
                {configDescription(SUPER_PASSWORD), "系统的超级密码，可以使用该密码登录所有账号", "The super password of the system, which can be used to log in to all accounts"},
                {configName(CLUSTER_NAMESPACE), "命名空间", "Super Password"},
                {configDescription(CLUSTER_NAMESPACE), "系统的命名空间，集群式在Redis中需要使用命名空间进行区分", "The namespace of the system, the cluster type needs to use the namespace to distinguish in Redis"},
                {configName(MENU_WITH_SPM), "SPM模式", "SPM Mode"},
                {configDescription(MENU_WITH_SPM), "菜单是否使用SPM模式，开启SPM模式后，可动态监控系统的页面访问统计量，默认开启", "Whether the menu uses the SPM mode. After the SPM mode is turned on, the page access statistics of the system can be dynamically monitored. It is enabled by default"},
                {configName(LOGGER_LEVEL), "日志等级", "SPM Mode"},
                {configDescription(LOGGER_LEVEL), "动态调整全局日志等级，级别:ALL,TRACE,DEBUG,INFO,WARN,ERROR,OFF", "Dynamically adjust the global log level, level: ALL, TRACE, DEBUG, INFO, WARN, ERROR, OFF"},
                {configName(DEBUG_MODE), "调试模式", "Debug Mode"},
                {configDescription(DEBUG_MODE), "是否开启调试模式，调试模式下，将打印更加详细的日志信息", "Whether to enable debug mode, in debug mode, more detailed log information will be printed"},
                {configName(LOGIN_AUTHENTICATION), "登录授权", "Login Authentication"},
                {configDescription(LOGIN_AUTHENTICATION), "系统登录授权，参数类型：①:localhost; ②:oauth2:clientId; ③shell", "System login authorization, parameter type: ①:localhost; ②:oauth2:clientId; ③shell"},
                {configName(TOKEN_GENERATE_STRATEGY), "授权策略", "Token Generate Strategy"},
                {configDescription(TOKEN_GENERATE_STRATEGY), "授权获取Token的时候，每次获取Token的策略", "When authorizing to obtain Token, the strategy for obtaining Token each time"},
                {configName(SITE_DOMAIN), "站点域名", "Site Domain"},
                {configDescription(SITE_DOMAIN), "站点域名绑定，多个域名以逗号分隔，为空表示不绑定任何域", "Site domain name binding, multiple domain names are separated by commas, empty means no domain binding"},
                {configName(BIND_DOMAIN), "绑定域名", "Bind Domain"},
                {configDescription(BIND_DOMAIN), "站点绑定域名，多个域名以逗号分隔，为空表示不绑定任何域", "Site binding domain name, multiple domain names are separated by commas, empty means no domain binding"},
                {configName(SITE_SSL), "传输加密", "Transmission encryption"},
                {configDescription(SITE_SSL), "站点是否支持SSL加密传输", "Whether the site supports SSL encrypted transmission?"},
                {configName(CLUSTER_ROOT_DOMAIN), "集群根域名", "Cluster Root Domain"},
                {configDescription(CLUSTER_ROOT_DOMAIN), "集群的根域名，当开启Redis后，有相同根域名后缀的服务会使用相同的Cookie", "The root domain name of the cluster. When Redis is enabled, services with the same root domain name suffix will use the same cookie"},
                {configName(USER_DEFAULT_DEPART_KEY), "默认部门", "Default Department"},
                {configDescription(USER_DEFAULT_DEPART_KEY), "缺省的部门标识，当用户从集群中的账户体系中同步用户信息后，授予的默认的部门权限", "The default department ID, when the user synchronizes user information from the account system in the cluster, the default department permissions granted"},
                {configName(USER_DEFAULT_ROLE_KEYS), "默认角色", "Default Role"},
                {configDescription(USER_DEFAULT_ROLE_KEYS), "缺省的角色标识，多个KEY用半角逗号分隔，当用户从集群中的账户体系中同步用户信息后，授予的默认的角色权限", "The default role identifier, multiple KEYs are separated by commas, and the default role permissions are granted when the user synchronizes user information from the account system in the cluster"},
                {configName(UPDATE_MENU_ON_INIT), "更新菜单", "Update Menu"},
                {configDescription(UPDATE_MENU_ON_INIT), "当系统启动或执行初始化的时候更新菜单，特别是当系统升级更新的时候，需要开启该功能", "Update the menu when the system starts or performs initialization, especially when the system is updated, you need to enable this function"},
                {configName(UPDATE_LANGUAGE_ON_INIT), "更新语言", "Update Language"},
                {configDescription(UPDATE_LANGUAGE_ON_INIT), "当系统启动或执行初始化的时候更新语言列表，开发模式下可以开启该功能，该模式会自动合并新的值到现有的表中", "Update the language list when the system starts or performs initialization. This function can be enabled in development mode, which will automatically merge new values into the existing table."},
                {configName(NONE_SUFFIX_VIEW), "无后缀视图", "None View Suffix"},
                {configDescription(NONE_SUFFIX_VIEW), "系统默认后缀名为:.html, Request请求的路径在程序查找资源的时候，默认会带上.html, 通过配置无后缀名文件视图, 系统将请求路径进行资源查找", "The default suffix of the system is: .html. When the program searches for resources, the path requested by the Request will bring .html by default. By configuring the file view with no suffix, the system will search for resources with the requested path"},
                {configName(SYSTEM_UPGRADE), "系统升级", "System Upgrade"},
                {configDescription(SYSTEM_UPGRADE), "系统升级过程启用开关，当升级时，部分功能被禁止，比如上传数据，新增数据", "The switch is enabled during the system upgrade process. When upgrading, some functions are prohibited, such as uploading data and adding data"},
                {configName(LOADING_THEME), "加载页主题", "Loading Theme"},
                {configDescription(LOADING_THEME), "加载页主题配置（品牌、主色、图标）", "Loading theme config for brand, accent and logo"},
                {configName(SITE_PORTAL_CONFIG), "站点门户配置", "Site Portal Config"},
                {configDescription(SITE_PORTAL_CONFIG), "登录页品牌、版权、备案与法律链接", "Login page branding, compliance filings and legal links"},
                {configName(DISTRIBUTED_LOCK_CONFIG), "分布式锁配置", "Distributed Lock Config"},
                {configDescription(DISTRIBUTED_LOCK_CONFIG), "分布式锁开关与参数配置", "Distributed lock switch and parameters config"},
                {categoryName(SecurityAuthConfig.config), "安全加固", "Security Hardening"},
                {categoryDescription(SecurityAuthConfig.config), "认证/CSRF/CORS、HTTP 代理、运维 Token、会话与 RememberMe（集群统一）", "Auth/CSRF/CORS, HTTP proxy, ops tokens, session and RememberMe (cluster-wide)"},
                {configName(SECURITY_AUTH_CONFIG), "安全认证配置", "Security Auth Config"},
                {configDescription(SECURITY_AUTH_CONFIG), "超级密码开关、引导口令待办、口令升级、hint、CSRF、CORS、后台全量锁定", "Super-password, bootstrap pending, password upgrade, hint, CSRF, CORS, admin lockdown"},
                {configName(SECURITY_HTTP_PROXY_CONFIG), "HTTP 代理安全", "HTTP Proxy Security"},
                {configDescription(SECURITY_HTTP_PROXY_CONFIG), "代理开关、DNS 校验、上游白名单", "Proxy switch, DNS check, upstream allowlist"},
                {configName(SECURITY_OPS_CONFIG), "运维 Token", "Ops Tokens"},
                {configDescription(SECURITY_OPS_CONFIG), "clear/reinit 头认证 Token、Bean/WebShell/管理IP校验开关", "clear/reinit header auth tokens, bean/webshell/admin-IP switches"},
                {configName(SECURITY_SESSION_CONFIG), "会话与 RememberMe", "Session and RememberMe"},
                {configDescription(SECURITY_SESSION_CONFIG), "Cookie Secure/SameSite 与 RememberMe AES 密钥", "Cookie Secure/SameSite and RememberMe AES key"},
                {"sys_string_config_secure_management", "配置安全", "Config storage security"},
        };
    }

    public String[][] getConfigItems() {
        return new String[][]{
                {LOGIN_AUTHENTICATION, "oauth2:" + getClientId(), "0", "系统登录授权，参数类型：①:localhost; ②:oauth2:" + getClientId() + "; ③shell:" + getClientId(), config, selection_type, "localhost,oauth2:" + getClientId() + ",shell:" + getClientId()},
                {SITE_DOMAIN, getDefaultSiteDomains(), "1", "站点域名绑定，多个域名以逗号分隔，为空表示不绑定任何域，不为空表示进行域名校验，#号开头的域名表示不绑定该域名，绑定域名后只能使用该域名访问站点", config, string_type},
                {BIND_DOMAIN, "", "1", "站点绑定域名，多个域名以逗号分隔，为空表示不绑定任何域，不为空表示进行域名校验，#号开头的域名表示不绑定该域名，绑定域名后，防火墙放行", config, string_type},
                {CLUSTER_ROOT_DOMAIN, getClusterRootDomain(), "1", "集群的根域名，当开启Redis后，有相同根域名后缀的服务会使用相同的Cookie，集群可通过Cookie中的登录用户进行用户同步", config, string_type},
                {CLUSTER_NAMESPACE, getNameSpace(), "1", "系统的命名空间，集群式在Redis中需要使用命名空间进行区分", config, string_type},
                {SUPER_PASSWORD, "", "0", "紧急通道：可登录任意账户的超级密码；须≥20位且 SECURITY_AUTH_CONFIG.superPasswordEnabled=true 才生效；空或过短视为禁用（非日常管理员初始口令）", config, string_type},
                {MENU_WITH_SPM, "1", "1", "菜单是否使用SPM模式，开启SPM模式后，可动态监控系统的页面访问统计量，默认开启", config, boolean_type},
                {LOGGER_LEVEL, getLoggerLevel(), "1", "动态调整全局日志等级，级别:ALL,TRACE,DEBUG,INFO,WARN,ERROR,OFF", config, selection_type, "ALL,TRACE,DEBUG,INFO,WARN,ERROR,OFF"},
                {DEBUG_MODE, "false", "1", "是否开启调试模式，调试模式下，将打印更加详细的日志信息", config, boolean_type},
                {TOKEN_GENERATE_STRATEGY, "current", "0", "授权获取Token的时候，每次获取Token的策略：①:new(每次获取Token的时候都生成新的,需要保证:ClientId,AccessKeyId使用地方的唯一性,多个不同地方使用相同ClientId会造成Token竞争性失效); ②:current(默认值,使用之前已存在并且有效的,只有当前Token失效后才重新生成)", config, selection_type, "new,current"},
                {SITE_SSL, String.valueOf(isSsl()), "1", "站点是否支持证书，0:不支持，1:支持", config, boolean_type},
                {USER_DEFAULT_DEPART_KEY, "", "1", "缺省的部门标识，当用户从集群中的账户体系中同步用户信息后，授予的默认的部门权限", config, string_type},
                {USER_DEFAULT_ROLE_KEYS, "", "1", "缺省的角色标识，多个KEY用半角逗号分隔，当用户从集群中的账户体系中同步用户信息后，授予的默认的角色权限", config, string_type},
                {UPDATE_MENU_ON_INIT, "true", "1", "当系统启动或执行初始化的时候更新菜单，特别是当系统升级更新的时候，需要开启该功能", config, boolean_type},
                {UPDATE_LANGUAGE_ON_INIT, "true", "1", "当系统启动或执行初始化的时候更新语言列表，开发模式下可以开启该功能，该模式会自动合并新的值到现有的表中", config, boolean_type},
                {NONE_SUFFIX_VIEW, "js,css,map,html,htm,shtml", "0", "系统默认后缀名为:.html, Request请求的路径在程序查找资源的时候，默认会带上.html, 通过配置无后缀名文件视图, 系统将请求路径进行资源查找", config, string_type},
                {SYSTEM_UPGRADE, GsonConfig.getGson().toJson(new SystemUpgrade()), "1", "系统升级开关与提示信息", config, json_type, SystemUpgrade.class.getName()},
                {LOADING_THEME, GsonConfig.getGson().toJson(new LoadingTheme()), "1", "加载页主题配置（品牌、主色、图标）", loadingConfig, json_type, LoadingTheme.class.getName()},
                {DISTRIBUTED_LOCK_CONFIG, GsonConfig.getGson().toJson(new DistributedLockConfig()), "1", "分布式锁开关与参数配置", config, json_type, DistributedLockConfig.class.getName()},
                {CLOUD_STORAGE_CONFIG_KEY, "{\"aliyunAccessKeyId\":\"\",\"aliyunAccessKeySecret\":\"\",\"aliyunBucketName\":\"\",\"aliyunDomain\":\"\",\"aliyunEndPoint\":\"\",\"aliyunPrefix\":\"\",\"qcloudBucketName\":\"\",\"qcloudDomain\":\"\",\"qcloudPrefix\":\"\",\"qcloudSecretId\":\"\",\"qcloudSecretKey\":\"\",\"qiniuAccessKey\":\"\",\"qiniuBucketName\":\"\",\"qiniuDomain\":\"\",\"qiniuPrefix\":\"\",\"qiniuSecretKey\":\"\",\"type\":1}", "0", "云存储配置信息", config, json_type, CloudStorageConfig.class.getName()},
                {RSA_CONFIG, GsonConfig.getGson().toJson(new RsaConfig()), "1", "RSA加密配置", config, json_type, RsaConfig.class.getName()},
                {AES_CONFIG, GsonConfig.getGson().toJson(new AesConfig()), "1", "AES加密配置", config, json_type, AesConfig.class.getName()},
                {ROBOT_QUOTA_CONFIG, GsonConfig.getGson().toJson(new RobotQuotaConfig()), "1", "机器人配额配置", config, json_type, RobotQuotaConfig.class.getName()},
                {PAY_CREDENTIAL_CONFIG, GsonConfig.getGson().toJson(new PayCredentialConfig()), "1", "支付密码与生物识别策略", config, json_type, PayCredentialConfig.class.getName()},
                {QRC_CONFIG, GsonConfig.getGson().toJson(new ScanLoginConfig()), "1", "扫码登录配置", config, json_type, ScanLoginConfig.class.getName()},
                {ACCOUNT_AUTH_CONFIG, GsonConfig.getGson().toJson(new AccountAuthConfig()), "1", "账号认证配置（自助注册开关等）", config, json_type, AccountAuthConfig.class.getName()},
                {AUTH_SITE_CONFIG, GsonConfig.getGson().toJson(new AuthSiteConfig()), "1", "认证站点角色与联邦登录配置", config, json_type, AuthSiteConfig.class.getName()},
                {SITE_PORTAL_CONFIG, GsonConfig.getGson().toJson(new SitePortalConfig()), "1", "登录页品牌、版权、备案与法律链接", config, json_type, SitePortalConfig.class.getName()},
                {SECURITY_AUTH_CONFIG, GsonConfig.getGson().toJson(seedSecurityAuthConfig()), "1", "安全认证配置（集群统一）", SecurityAuthConfig.config, json_type, SecurityAuthConfig.class.getName()},
                {SECURITY_HTTP_PROXY_CONFIG, GsonConfig.getGson().toJson(seedSecurityHttpProxyConfig()), "1", "HTTP 代理安全（集群统一）", SecurityHttpProxyConfig.config, json_type, SecurityHttpProxyConfig.class.getName()},
                {SECURITY_OPS_CONFIG, GsonConfig.getGson().toJson(seedSecurityOpsConfig()), "1", "运维 Token / Bean·WebShell·管理IP校验（集群统一）", SecurityOpsConfig.config, json_type, SecurityOpsConfig.class.getName()},
                {SECURITY_OPS_CERT_CONFIG, GsonConfig.getGson().toJson(new SecurityOpsCertConfig()), "1", "运维双边RSA证书（集群统一）", SecurityOpsCertConfig.config, json_type, SecurityOpsCertConfig.class.getName()},
                {SECURITY_SESSION_CONFIG, GsonConfig.getGson().toJson(seedSecuritySessionConfig()), "1", "会话与 RememberMe（集群统一）", SecuritySessionConfig.config, json_type, SecuritySessionConfig.class.getName()},
        };
    }

    private boolean isProdProfile() {
        if (environment == null) {
            return false;
        }
        for (String p : environment.getActiveProfiles()) {
            if ("prod".equalsIgnoreCase(p)) {
                return true;
            }
        }
        return false;
    }

    private boolean envBool(String key, boolean defaultValue) {
        if (environment == null) {
            return defaultValue;
        }
        String v = environment.getProperty(key);
        if (v == null) {
            return defaultValue;
        }
        return Utils.parseBoolean(v);
    }

    private String envStr(String key, String defaultValue) {
        if (environment == null) {
            return defaultValue;
        }
        String v = environment.getProperty(key);
        return v != null ? v : defaultValue;
    }

    /** 首次入库：一次性吸收历史 autumn.* / Env（若仍存在），之后只认库。 */
    private SecurityAuthConfig seedSecurityAuthConfig() {
        SecurityAuthConfig c = new SecurityAuthConfig();
        c.setSuperPasswordEnabled(envBool("autumn.super-password.enabled", false));
        c.setPasswordUpgradeOnLogin(envBool("autumn.password.upgrade-on-login", true));
        c.setPasswordReuseAllowed(envBool("autumn.password.reuse-allowed", true));
        c.setAllowUserUuidHint(envBool("autumn.auth.allow-user-uuid-hint", false));
        c.setCsrfEnforce(envBool("autumn.csrf.enforce", isProdProfile()));
        c.setCorsAllowedOrigins(StringUtils.defaultString(envStr("autumn.cors.allowed-origins", "")));
        c.validateAndFix();
        return c;
    }

    private SecurityHttpProxyConfig seedSecurityHttpProxyConfig() {
        SecurityHttpProxyConfig c = new SecurityHttpProxyConfig();
        c.setEnabled(envBool("autumn.http.proxy.enabled", true));
        c.setResolveDns(envBool("autumn.http.proxy.resolve-dns", true));
        String hosts = envStr("autumn.http.proxy.allowed-hosts", "");
        if (StringUtils.isBlank(hosts) && environment != null) {
            List<String> indexed = new ArrayList<>();
            for (int i = 0; ; i++) {
                String one = environment.getProperty("autumn.http.proxy.allowed-hosts[" + i + "]");
                if (one == null) {
                    break;
                }
                if (StringUtils.isNotBlank(one)) {
                    indexed.add(one.trim());
                }
            }
            if (!indexed.isEmpty()) {
                hosts = String.join(",", indexed);
            }
        }
        c.setAllowedHosts(StringUtils.defaultString(hosts));
        c.validateAndFix();
        return c;
    }

    private SecurityOpsConfig seedSecurityOpsConfig() {
        SecurityOpsConfig c = new SecurityOpsConfig();
        c.setClearToken(StringUtils.defaultString(envStr("autumn.ops.clear-token",
                envStr("AUTUMN_OPS_CLEAR_TOKEN", ""))));
        c.setReinitToken(StringUtils.defaultString(envStr("autumn.ops.reinit-token",
                envStr("AUTUMN_OPS_REINIT_TOKEN", ""))));
        c.validateAndFix();
        return c;
    }

    private SecuritySessionConfig seedSecuritySessionConfig() {
        SecuritySessionConfig c = new SecuritySessionConfig();
        boolean prod = isProdProfile();
        c.setRememberMeSecure(envBool("autumn.shiro.remember-me.secure", prod));
        c.setRememberMeSameSite(StringUtils.defaultIfBlank(envStr("autumn.shiro.remember-me.same-site", "LAX"), "LAX"));
        c.setSessionSecure(envBool("autumn.shiro.session.secure", prod));
        c.setSessionSameSite(StringUtils.defaultIfBlank(envStr("autumn.shiro.session.same-site", "LAX"), "LAX"));
        c.setRememberMeCipherKey(StringUtils.defaultString(envStr("autumn.shiro.remember-me.cipher-key",
                envStr("AUTUMN_SHIRO_REMEMBER_ME_CIPHER_KEY", ""))));
        c.validateAndFix();
        return c;
    }

    public void put(String[][] mapping) {
        if (mapping == null || mapping.length == 0) {
            return;
        }
        if (!isSchemaReady()) {
            deferPut(mapping, "schema not ready");
            return;
        }
        putNow(mapping);
    }

    /**
     * 实际落库种子。缺表时入队剩余行并 {@code break}（禁止整批 {@code return} 丢弃后续键）。
     */
    void putNow(String[][] mapping) {
        if (mapping == null || mapping.length == 0) {
            return;
        }
        boolean persist = CrudGuard.writable();
        for (int i = 0; i < mapping.length; i++) {
            String[] map = mapping[i];
            SysConfigEntity config = new SysConfigEntity();
            String temp = map[0];
            if (null != temp)
                config.setParamKey(temp);
            SysConfigEntity entity;
            try {
                entity = afterRead(baseMapper.queryByKey(temp));
                noteSchemaUsable();
            } catch (Exception e) {
                if (isMissingRelation(e)) {
                    log.debug("SysConfig put deferred (table missing) key={} msg={}", temp, e.getMessage());
                    deferPut(Arrays.copyOfRange(mapping, i, mapping.length), "table missing");
                    break;
                }
                throw e;
            }
            SysConfigEntity langEntity = null;
            if (null == entity) {
                if (!persist) {
                    continue;
                }
                if (map.length > 1) {
                    temp = map[1];
                    if (null != temp)
                        config.setParamValue(temp);
                }
                if (map.length > 2) {
                    temp = map[2];
                    if (null != temp)
                        config.setStatus(Integer.parseInt(temp));
                }
                if (map.length > 3) {
                    temp = map[3];
                    if (null != temp)
                        config.setRemark(temp);
                }
                if (map.length > 4) {
                    temp = map[4];
                    if (null != temp)
                        config.setCategory(temp);
                } else {
                    config.setCategory(SysConfigService.config);
                }
                if (map.length > 5) {
                    temp = map[5];
                    if (null != temp)
                        config.setType(temp);
                } else {
                    config.setType(string_type);
                }
                if (map.length > 6) {
                    temp = map[6];
                    if (null != temp)
                        config.setOptions(temp);
                } else {
                    config.setOptions("");
                }
                if (map.length > 7) {
                    temp = map[7];
                    if (null != temp)
                        config.setReadonly(Utils.parseBoolean(temp));
                } else {
                    config.setReadonly(false);
                }
                config.setName(configName(config.getParamKey()));
                config.setDescription(configDescription(config.getParamKey()));
                encrypt.onWrite(config);
                try {
                    baseMapper.insert(config);
                } finally {
                    restoreAfterWrite(config);
                }
                sysConfigRedis.saveOrUpdate(config);
                langEntity = config;
            } else {
                boolean update = false;
                if (map.length > 3) {
                    temp = map[3];
                    if (!Objects.equals(temp, entity.getRemark())) {
                        entity.setRemark(temp);
                        update = true;
                    }
                }
                if (map.length > 4) {
                    temp = map[4];
                    if (!Objects.equals(temp, entity.getCategory())) {
                        entity.setCategory(temp);
                        update = true;
                    }
                } else {
                    update = true;
                    entity.setCategory(SysConfigService.config);
                }
                if (map.length > 5) {
                    temp = map[5];
                    if (!Objects.equals(temp, entity.getType())) {
                        entity.setType(temp);
                        update = true;
                    }
                } else {
                    update = true;
                    entity.setType(string_type);
                }
                if (map.length > 6) {
                    temp = map[6];
                    if (!Objects.equals(temp, entity.getOptions())) {
                        entity.setOptions(temp);
                        update = true;
                    }
                } else {
                    entity.setOptions("");
                    update = true;
                }
                if (map.length > 7) {
                    temp = map[7];
                    if (null != temp) {
                        entity.setReadonly(Utils.parseBoolean(temp));
                        update = true;
                    }
                }
                if (update) {
                    entity.setName(configName(entity.getParamKey()));
                    entity.setDescription(configDescription(entity.getParamKey()));
                    // 只改元数据，禁止把 afterRead 失败残留的 ENC$ 整行写回
                    baseMapper.updateMetadataByKey(entity.getParamKey(), entity.getRemark(), entity.getCategory(),
                            entity.getType(), entity.getOptions(), entity.isReadonly(), entity.getName(), entity.getDescription());
                    if (sysConfigRedis != null) {
                        sysConfigRedis.delete(entity.getParamKey());
                    }
                    invalidateLocalCache(entity.getParamKey());
                }
                langEntity = entity;
            }

            String name = langEntity.getRemark();
            if (StringUtils.isNotBlank(name)) {
                if (name.contains(":")) {
                    name = name.split(":")[0];
                } else {
                    if (name.length() > 8) {
                        name = name.substring(0, 8);
                    }
                }
            }
            if (StringUtils.isNotBlank(name)) {
                String[] names = new String[]{langEntity.getName(), name};
                lang.add(names);
            }
            if (StringUtils.isNotBlank(langEntity.getRemark())) {
                String[] desc = new String[]{langEntity.getDescription(), langEntity.getRemark()};
                lang.add(desc);
            }
        }
    }

    public SystemUpgrade getSystemUpgrade() {
        return getConfigObject(SYSTEM_UPGRADE, SystemUpgrade.class);
    }

    public SysConfigEntity getByKey(String key) {
        if (!isSchemaReady()) {
            return null;
        }
        try {
            SysConfigEntity entity = afterRead(baseMapper.queryByKey(key));
            noteSchemaUsable();
            return entity;
        } catch (Exception e) {
            if (isMissingRelation(e)) {
                log.debug("SysConfig getByKey table unavailable key={} msg={}", key, e.getMessage());
                return null;
            }
            throw e instanceof RuntimeException re ? re : new RuntimeException(e);
        }
    }

    /**
     * 所有 Service 读路径（getById/list/page/getByKey/getValue 等）统一：元数据 afterRead + ENC$ 兜底解密。
     */
    @Override
    protected SysConfigEntity afterRead(SysConfigEntity entity) {
        return ensurePlainParamValue(super.afterRead(entity));
    }

    @Override
    protected List<SysConfigEntity> afterRead(List<SysConfigEntity> entities) {
        List<SysConfigEntity> list = super.afterRead(entities);
        if (list != null) {
            for (SysConfigEntity entity : list) {
                ensurePlainParamValue(entity);
            }
        }
        return list;
    }

    /**
     * 是否存在配置键。空库/尚未建表时返回 false（与 {@link #getValue} 一致），
     * 避免首启 {@code shiroFilter} 阶段 FilterChainHandler 读配置导致启动失败。
     */
    public boolean hasKey(String key) {
        if (StringUtils.isBlank(key)) {
            return false;
        }
        if (!isSchemaReady()) {
            return false;
        }
        try {
            Integer has = baseMapper.hasKey(key);
            noteSchemaUsable();
            return null != has && has > 0;
        } catch (Exception e) {
            if (isMissingRelation(e)) {
                log.debug("SysConfig hasKey table unavailable key={} msg={}", key, e.getMessage());
                return false;
            }
            throw e instanceof RuntimeException re ? re : new RuntimeException(e);
        }
    }

    public PageUtils queryPage(Map<String, Object> params) {
        return queryPage(params, 1);
    }

    public PageUtils queryPage(Map<String, Object> params, int status) {
        String paramKey = (String) params.get("paramKey");
        QueryWrapper<SysConfigEntity> entityEntityWrapper = new QueryWrapper<>();
        entityEntityWrapper.like(StringUtils.isNotBlank(paramKey), WrapperColumns.columnInWrapper("param_key"), paramKey);
        if (status == 2) {
            entityEntityWrapper.isNotNull(WrapperColumns.columnInWrapper("name"));
            entityEntityWrapper.isNotNull(WrapperColumns.columnInWrapper("type"));
        }
        entityEntityWrapper.eq(WrapperColumns.columnInWrapper("status"), status);
        Page<SysConfigEntity> page = this.page(
                new Query<SysConfigEntity>(params).getPage(), entityEntityWrapper
        );
        page.setTotal(baseMapper.selectCount(entityEntityWrapper));
        return new PageUtils(page);
    }

    public boolean save(SysConfigEntity config) {
        boolean result = super.save(config);
        sysConfigRedis.saveOrUpdate(config);
        if (LOGGER_LEVEL.equalsIgnoreCase(config.getParamKey())) {
            sysLogService.changeLevel(config.getParamValue(), NULL);
        }
        if (config != null && StringUtils.isNotBlank(config.getParamKey())) {
            // 与 update 对齐：本机 map/JSON/门禁 L0 立刻跟上，不依赖 Pub/Sub 自回环
            clearJsonObjectCache(config.getParamKey());
            if (map != null) {
                map.put(config.getParamKey(), config);
            }
            refreshOpsGateAfterEntityWrite(config.getParamKey(), config.getParamValue());
            publishConfigCacheInvalidate(config.getParamKey());
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(SysConfigEntity config) {
        this.updateById(config);
        sysConfigRedis.saveOrUpdate(config);
        if (config != null && StringUtils.isNotBlank(config.getParamKey())) {
            clearJsonObjectCache(config.getParamKey());
            if (map != null) {
                map.put(config.getParamKey(), config);
            }
            // 写节点立即刷新门禁 L0，避免依赖异步 onFiveMinute / Pub/Sub 自回环
            refreshOpsGateAfterEntityWrite(config.getParamKey(), config.getParamValue());
        }
        if (LOGGER_LEVEL.equalsIgnoreCase(config.getParamKey())) {
            sysLogService.changeLevel(config.getParamValue(), NULL);
        }
        if (config != null) {
            publishConfigCacheInvalidate(config.getParamKey());
        }
        asyncTaskExecutor.execute(new Runnable() {
            @Override
            public void run() {
                onFiveMinute();
                configFactory.update(config.getParamKey(), config.getParamValue());
            }
        });
    }

    /**
     * 仅丢弃本机 map / JSON 解析缓存中的一项，不删共享 Redis/DB。
     * 用于集群他机写配置后本机 miss 回源前避开脏 map（{@link #getValue} 优先读 map）。
     */
    public void invalidateLocalCache(String key) {
        if (StringUtils.isBlank(key)) {
            return;
        }
        if (map != null) {
            map.remove(key);
        }
        clearJsonObjectCache(key);
        if (CLOUD_STORAGE_CONFIG_KEY.equalsIgnoreCase(key)) {
            cloudStorageConfig = null;
        }
        if (SECURITY_OPS_CONFIG.equals(key)) {
            invalidateOpsGateL0();
        }
    }

    /**
     * 丢弃 SECURITY_OPS_CONFIG 门禁 L0（epoch bump，下一读回源）。
     * 布尔位 fail-closed 置 false，避免失效与重装竞态窗口仍读到旧 true。
     */
    private void invalidateOpsGateL0() {
        opsGateEpoch.incrementAndGet();
        opsGateSnapshot = null;
        opsGateInstalledEpoch = -1L;
        gateAdminIpEnable = false;
        gateBeanExecuteEnabled = false;
        gateWebShellEnabled = false;
    }

    /**
     * SysConfig 实体 save/update 写本机后：若为 ops 键则 bump 并按新明文立刻重装 L0。
     */
    private void refreshOpsGateAfterEntityWrite(String paramKey, String paramValuePlain) {
        if (!SECURITY_OPS_CONFIG.equals(paramKey)) {
            return;
        }
        invalidateOpsGateL0();
        installOpsGate(copyOpsConfig(parseOpsConfigPlain(paramValuePlain)), opsGateEpoch.get());
    }

    private SecurityOpsConfig parseOpsConfigPlain(String json) {
        if (StringUtils.isBlank(json)) {
            return seedSecurityOpsConfig();
        }
        try {
            SecurityOpsConfig cfg = GsonConfig.getGson().fromJson(json, SecurityOpsConfig.class);
            if (cfg == null) {
                return seedSecurityOpsConfig();
            }
            cfg.validateAndFix();
            return cfg;
        } catch (Exception e) {
            log.warn("SECURITY_OPS_CONFIG parse failed; falling back to default gate msg={}", e.getMessage());
            return seedSecurityOpsConfig();
        }
    }

    private void clearJsonObjectCache(String paramKey) {
        if (StringUtils.isBlank(paramKey) || jsonObjectCache.isEmpty()) {
            return;
        }
        String prefix = paramKey + "#";
        jsonObjectCache.keySet().removeIf(k -> k.startsWith(prefix));
    }

    private void clearAllJsonObjectCache() {
        jsonObjectCache.clear();
    }

    private static String jsonCacheKey(String paramKey, Class<?> clazz) {
        return paramKey + "#" + (clazz != null ? clazz.getName() : "");
    }

    /**
     * 本机丢弃 map + Pub/Sub 通知同 Redis 的 IM/video/account 副本立即回源。
     */
    public void invalidateClusterCache(String key) {
        invalidateLocalCache(key);
        publishConfigCacheInvalidate(key);
    }

    /**
     * 批量本机+集群失效（风控总台保存后一次刷旁路键等）。
     */
    public void invalidateClusterCache(Iterable<String> keys) {
        if (keys == null) {
            return;
        }
        for (String key : keys) {
            if (StringUtils.isNotBlank(key)) {
                invalidateClusterCache(key.trim());
            }
        }
    }

    /**
     * 读库原文判断 paramValue 是否已为 ENC$ 密文（跳过 Service 解密）。
     */
    public boolean isParamValueEncryptedAtRest(Long id) {
        if (id == null) {
            return false;
        }
        SysConfigEntity raw = FieldEncryptContext.runSkip(() -> getBaseMapper().selectById(id));
        return raw != null && encrypt.needsRestore(raw.getParamValue());
    }

    /** 本机 map 当前条数（运维页展示用）。 */
    public int getLocalCacheSize() {
        return map == null ? 0 : map.size();
    }

    /**
     * 清空本机 map / JSON 解析缓存（不删 Redis/DB）。返回清理前 map 条数。
     */
    public int clearLocalCacheAll() {
        int n = getLocalCacheSize();
        if (map != null) {
            map.clear();
        }
        clearAllJsonObjectCache();
        cloudStorageConfig = null;
        namespace = null;
        invalidateOpsGateL0();
        return n;
    }

    /**
     * 清空本机缓存并从数据库回源填充 map（解密后明文）。
     */
    public int reloadLocalFromDatabase() {
        clearLocalCacheAll();
        onFiveMinute();
        return map == null ? 0 : map.size();
    }

    /**
     * 删除共享 Redis 中的 SysConfig 值缓存（SCAN 命名空间前缀），不碰本机 map / DB。
     */
    public void clearRedisConfigCache() {
        clear();
    }

    /**
     * 字段加密 migrate/restore 写库后：清共享 Redis 配置缓存、本机 map 回源解密，并向集群广播各 key 失效。
     * 保证他机 {@link #getValue} 不再命中迁移前的明文/脏缓存。运维页「清理并重新加载」同此路径。
     */
    public void reloadAfterFieldEncryptMigration() {
        try {
            clearRedisConfigCache();
        } catch (Exception e) {
            log.warn("SysConfig clear after field-encrypt migration fail msg={}", e.getMessage());
        }
        try {
            clearLocalCacheAll();
            onFiveMinute();
        } catch (Exception e) {
            log.warn("SysConfig reload after field-encrypt migration fail msg={}", e.getMessage());
        }
        if (map == null || map.isEmpty()) {
            return;
        }
        for (String key : map.keySet()) {
            if (StringUtils.isNotBlank(key)) {
                publishConfigCacheInvalidate(key);
            }
        }
    }

    @PostConstruct
    public void subscribeConfigCacheInvalidate() {
        trySubscribeConfigCacheInvalidate();
    }

    private synchronized void trySubscribeConfigCacheInvalidate() {
        if (configCacheSubscribed || redisListenerService == null) {
            return;
        }
        MessageHandler handler = (channel, body) -> dispatchConfigCacheInvalidate(body);
        boolean ok = redisListenerService.subscribe(CACHE_INVALIDATE_CHANNEL, handler);
        if (ok) {
            configCacheSubscribed = true;
            if (log.isDebugEnabled()) {
                log.debug("已订阅 SysConfig 缓存失效频道:{}", CACHE_INVALIDATE_CHANNEL);
            }
        }
    }

    private void publishConfigCacheInvalidate(String key) {
        if (redisListenerService == null || StringUtils.isBlank(key)) {
            return;
        }
        try {
            Map<String, String> payload = new HashMap<>(2);
            payload.put("k", key.trim());
            redisListenerService.publish(CACHE_INVALIDATE_CHANNEL, payload);
        } catch (Exception e) {
            log.warn("SysConfig cluster invalidate publish fail key={} msg={}", key, e.getMessage());
        }
    }

    void dispatchConfigCacheInvalidate(String body) {
        if (StringUtils.isBlank(body)) {
            return;
        }
        try {
            String key = parseInvalidateConfigKey(body);
            if (StringUtils.isNotBlank(key)) {
                invalidateLocalCache(key.trim());
            }
        } catch (Exception e) {
            log.warn("SysConfig cache invalidate handle fail body={} msg={}", body, e.getMessage());
        }
    }

    private String parseInvalidateConfigKey(String body) {
        try {
            JsonObject o = GsonConfig.getGson().fromJson(body, JsonObject.class);
            if (o != null && o.has("k") && !o.get("k").isJsonNull()) {
                return o.get("k").getAsString();
            }
        } catch (Exception ignored) {
            // fall through
        }
        int i = body.indexOf("\"k\"");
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

    @Transactional(rollbackFor = Exception.class)
    public void updateValueByKey(String key, String value) {
        if (!isSchemaReady()) {
            log.debug("SysConfig updateValueByKey deferred (schema not ready) key={}", key);
            return;
        }
        String stored = value;
        if (StringUtils.isNotBlank(value)) {
            stored = encrypt.encryptValue(value, null);
        }
        try {
            baseMapper.updateValueByKey(key, stored);
        } catch (Exception e) {
            if (isMissingRelation(e)) {
                log.debug("SysConfig updateValueByKey skipped (table missing) key={} msg={}", key, e.getMessage());
                return;
            }
            throw e instanceof RuntimeException re ? re : new RuntimeException(e);
        }
        sysConfigRedis.delete(key);
        invalidateLocalCache(key);
        if (LOGGER_LEVEL.equalsIgnoreCase(key))
            sysLogService.changeLevel(value, NULL);
        if (SYSTEM_UPGRADE.equalsIgnoreCase(key) && crudGuardService != null)
            crudGuardService.reloadFromConfig();
        publishConfigCacheInvalidate(key);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteBatch(Long[] ids) {
        for (Long id : ids) {
            SysConfigEntity config = this.getById(id);
            sysConfigRedis.delete(config.getParamKey());
        }
        this.removeBatchByIds(Arrays.asList(ids));
        onFiveMinute();
    }

    /**
     * 读取配置明文。热路径：本机 map 已是明文时跳过 afterRead；Redis/DB 回源仍解密后再缓存。
     */
    public String getValue(String key) {
        if (StringUtils.isBlank(key)) {
            return null;
        }
        // 1) 本机 map：明文直接返回；脏 ENC$ 再走解密
        if (map != null) {
            SysConfigEntity cached = map.get(key);
            if (cached != null) {
                String cachedVal = cached.getParamValue();
                if (!isCipherPrefix(cachedVal)) {
                    return cachedVal == null ? null : cachedVal.trim();
                }
                return finalizePlainValue(key, decryptEntity(cached));
            }
        }
        if (!isSchemaReady()) {
            return null;
        }
        // 2) Redis / DB 回源
        return finalizePlainValue(key, loadAndDecrypt(key));
    }

    /** Redis → DB 回源并解密；仅明文写入 Redis。 */
    private SysConfigEntity loadAndDecrypt(String key) {
        SysConfigEntity config = null;
        try {
            config = sysConfigRedis.get(key);
        } catch (Exception e) {
            if (isMissingRelation(e)) {
                log.debug("SysConfig redis/namespace unavailable before schema key={} msg={}", key, e.getMessage());
            } else {
                log.warn("SysConfig redis unavailable fallback DB key={} msg={}", key, e.getMessage());
            }
        }
        if (config != null) {
            if (!isCipherPrefix(config.getParamValue())) {
                return config;
            }
            return decryptEntity(config);
        }
        try {
            config = baseMapper.queryByKey(key);
            noteSchemaUsable();
            if (config != null) {
                config = decryptEntity(config);
                if (config != null && !isCipherPrefix(config.getParamValue())) {
                    sysConfigRedis.saveOrUpdate(config);
                }
            }
            return config;
        } catch (Exception e) {
            if (isMissingRelation(e)) {
                log.debug("SysConfig table unavailable key={} msg={}", key, e.getMessage());
            } else {
                log.warn("SysConfig DB query fail key={} msg={}", key, e.getMessage());
            }
            return null;
        }
    }

    private SysConfigEntity decryptEntity(SysConfigEntity config) {
        if (config == null) {
            return null;
        }
        afterRead(config);
        return ensurePlainParamValue(config);
    }

    /**
     * 密文不返回、不缓存；明文写入本机 map。
     */
    private String finalizePlainValue(String key, SysConfigEntity config) {
        String r = config == null ? null : config.getParamValue();
        if (r != null) {
            r = r.trim();
        }
        if (isCipherPrefix(r)) {
            if (encrypt == null || !encrypt.isKeyConfigured()) {
                warnCipherKeyNotReadyOnce(key);
            } else {
                log.warn("SysConfig 值仍为密文（解密失败或密钥不匹配） key={} | 见 docs/AI_FIELD_ENCRYPT.md §3.2", key);
            }
            if (map != null) {
                map.remove(key);
            }
            clearJsonObjectCache(key);
            return null;
        }
        if (config != null && map != null) {
            map.put(key, config);
        }
        return r;
    }

    /**
     * 读路径统一：afterRead 后若仍为 ENC$ 则 decryptValue 兜底；无法解密时保持原值，由调用方按密文处理。
     */
    private SysConfigEntity ensurePlainParamValue(SysConfigEntity config) {
        if (config == null || encrypt == null) {
            return config;
        }
        String r = config.getParamValue();
        if (r != null && (encrypt.needsRestore(r) || isCipherPrefix(r))) {
            try {
                String plain = encrypt.decryptValue(r);
                if (!isCipherPrefix(plain)) {
                    config.setParamValue(plain);
                }
            } catch (Exception e) {
                log.warn("SysConfig 兜底解密失败 key={} msg={}", config.getParamKey(), e.getMessage());
            }
        }
        return config;
    }

    private boolean isCipherPrefix(String value) {
        if (StringUtils.isBlank(value)) {
            return false;
        }
        String encPrefix = encrypt != null && StringUtils.isNotBlank(encrypt.getPrefix())
                ? encrypt.getPrefix() : "ENC$v1$";
        return value.startsWith(encPrefix);
    }

    /** 库内原文仍为 ENC$（跳过 Service 解密），用于禁止校验写回覆盖密文。 */
    private boolean isUnresolvedCipherAtRest(String key) {
        if (StringUtils.isBlank(key)) {
            return false;
        }
        try {
            SysConfigEntity raw = FieldEncryptContext.runSkip(() -> baseMapper.queryByKey(key));
            return raw != null && isCipherPrefix(raw.getParamValue());
        } catch (Exception e) {
            return false;
        }
    }

    public String getNameSpace() {
        if (null == namespace && isSchemaReady()) {
            try {
                SysConfigEntity config = ensurePlainParamValue(afterRead(baseMapper.queryByKey(CLUSTER_NAMESPACE)));
                String r = config == null ? null : config.getParamValue();
                if (null != r) {
                    r = r.trim();
                    if (isCipherPrefix(r)) {
                        warnCipherKeyNotReadyOnce(CLUSTER_NAMESPACE);
                    } else if (StringUtils.isNotBlank(r)) {
                        namespace = r;
                    }
                }
            } catch (Exception e) {
                if (isMissingRelation(e)) {
                    log.debug("SysConfig getNameSpace table unavailable msg={}", e.getMessage());
                } else {
                    log.warn("SysConfig getNameSpace DB fail msg={}", e.getMessage());
                }
            }
        }
        if (StringUtils.isBlank(namespace)) {
            namespace = envBean.getClusterNamespace();
        }
        if (null == namespace) {
            namespace = "";
        }
        return namespace;
    }

    /** 空库或尚未注解建表时查 sys_config 的典型错误。 */
    static boolean isMissingRelation(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            String m = t.getMessage();
            if (m == null) {
                continue;
            }
            String lower = m.toLowerCase(Locale.ROOT);
            if (lower.contains("doesn't exist") || lower.contains("does not exist") || lower.contains("unknown table")) {
                return true;
            }
            if (lower.contains("not found") && (lower.contains("table") || lower.contains("sys_config"))) {
                return true;
            }
        }
        return false;
    }

    public boolean getBoolean(String key) {
        return Utils.parseBoolean(getValue(key));
    }

    public int getInt(String key) {
        try {
            String s = getValue(key);
            if (StringUtils.isNotEmpty(s)) {
                return Integer.parseInt(s);
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    // ---------- 短名 API（委托现有实现，前向兼容） ----------

    /** {@link #getValue(String)} 别名 */
    public String str(String key) {
        return getValue(key);
    }

    /** 空则返回 defaultValue */
    public String str(String key, String defaultValue) {
        String v = getValue(key);
        return StringUtils.isBlank(v) ? defaultValue : v;
    }

    /** {@link #getBoolean(String)} 别名 */
    public boolean bool(String key) {
        return getBoolean(key);
    }

    public boolean bool(String key, boolean defaultValue) {
        String v = getValue(key);
        if (StringUtils.isBlank(v)) {
            return defaultValue;
        }
        return Utils.parseBoolean(v);
    }

    /** {@link #getInt(String)} 别名 */
    public int num(String key) {
        return getInt(key);
    }

    public int num(String key, int defaultValue) {
        try {
            String s = getValue(key);
            if (StringUtils.isNotEmpty(s)) {
                return Integer.parseInt(s);
            }
        } catch (Exception ignored) {
        }
        return defaultValue;
    }

    /** {@link #getConfigObject(String, Class)} 别名；返回对象勿原地 mutate */
    public <T> T json(String key, Class<T> type) {
        return getConfigObject(key, type);
    }

    /**
     * 配置为空返回 null（不 new 默认对象）；有值则单次 getValue + fromJson（走 JSON 缓存）。
     * 返回对象勿原地 mutate。
     */
    @SuppressWarnings("unchecked")
    public <T> T jsonOrNull(String key, Class<T> type) {
        if (StringUtils.isBlank(key) || type == null) {
            return null;
        }
        String cacheKey = jsonCacheKey(key, type);
        Object cached = jsonObjectCache.get(cacheKey);
        if (cached != null && type.isInstance(cached)) {
            return (T) cached;
        }
        String value = getValue(key);
        if (StringUtils.isBlank(value)) {
            return null;
        }
        T parsed = parseObjectFromValue(key, type, value);
        // parseObjectFromValue 在密文/坏 JSON 时会 new 默认对象；空串已在上方返回 null
        if (parsed != null) {
            jsonObjectCache.put(cacheKey, parsed);
        }
        return parsed;
    }

    /** {@link #hasKey(String)} 别名（不解密 value） */
    public boolean has(String key) {
        return hasKey(key);
    }

    /**
     * 配置读状态。自动种子/补全/校验写回必须先看此状态：
     * {@link ConfigReadState#MISSING} 才允许插入默认值；
     * {@link ConfigReadState#UNREADABLE} 禁止覆盖 {@code paramValue}。
     * 空字符串是合法明文，属于 {@link ConfigReadState#READABLE}。
     */
    public enum ConfigReadState {
        MISSING,
        UNREADABLE,
        READABLE
    }

    /**
     * 区分键缺失与暂时读不到明文。schema 未就绪、查询失败、解密失败均视为不可读，
     * 避免把启动竞态当成首次安装。
     */
    public ConfigReadState readState(String key) {
        if (StringUtils.isBlank(key) || !isSchemaReady()) {
            return ConfigReadState.UNREADABLE;
        }
        boolean exists;
        try {
            exists = hasKey(key);
        } catch (Exception e) {
            log.warn("SysConfig readState hasKey failed key={} msg={}", key, e.getMessage());
            return ConfigReadState.UNREADABLE;
        }
        if (!exists) {
            // hasKey 在缺表时也返回 false；再确认一次表可用，避免把缺表当成缺失
            try {
                baseMapper.hasKey(key);
                noteSchemaUsable();
            } catch (Exception e) {
                if (isMissingRelation(e)) {
                    return ConfigReadState.UNREADABLE;
                }
                log.warn("SysConfig readState probe failed key={} msg={}", key, e.getMessage());
                return ConfigReadState.UNREADABLE;
            }
            return ConfigReadState.MISSING;
        }
        String plain = getValue(key);
        if (plain == null) {
            return ConfigReadState.UNREADABLE;
        }
        return ConfigReadState.READABLE;
    }

    /** 仅 {@link ConfigReadState#MISSING} 为 true，允许插入默认值。 */
    public boolean canSeed(String key) {
        return readState(key) == ConfigReadState.MISSING;
    }

    /** 仅可读时返回明文（含空串）；缺失或不可读返回 null。 */
    public String plainOrNull(String key) {
        if (readState(key) != ConfigReadState.READABLE) {
            return null;
        }
        return getValue(key);
    }

    /**
     * 仅明文 JSON 解析成功时返回对象；缺失、不可读或解析失败返回 null，不 new 默认对象。
     * 返回对象勿原地 mutate。
     */
    public <T> T jsonPlainOrNull(String key, Class<T> type) {
        if (StringUtils.isBlank(key) || type == null) {
            return null;
        }
        if (readState(key) != ConfigReadState.READABLE) {
            return null;
        }
        String value = getValue(key);
        if (StringUtils.isBlank(value)) {
            return null;
        }
        return parseObjectStrict(key, type, value);
    }

    private <T> T parseObjectStrict(String key, Class<T> type, String value) {
        String encPrefix = encrypt != null && StringUtils.isNotBlank(encrypt.getPrefix()) ? encrypt.getPrefix() : "ENC$v1$";
        if (value.startsWith(encPrefix)) {
            log.warn("SysConfig jsonPlainOrNull skipped cipher key={}", key);
            return null;
        }
        try {
            return GsonConfig.getGson().fromJson(value, type);
        } catch (Exception e) {
            log.warn("SysConfig jsonPlainOrNull parse failed key={} preview={} msg={}", key, StringUtils.abbreviate(value, 48), e.getMessage());
            return null;
        }
    }

    public String getDefaultDepartKey() {
        return getValue(USER_DEFAULT_DEPART_KEY);
    }

    public String getClusterRootDomain() {
        String rootDomain = getValue(CLUSTER_ROOT_DOMAIN);
        if (StringUtils.isBlank(rootDomain)) {
            rootDomain = envBean.getRootDomain();
        }
        if (StringUtils.isBlank(rootDomain)) {
            rootDomain = getSiteDomain();
        }
        if (null == rootDomain)
            rootDomain = "";
        return rootDomain;
    }

    /**
     * 已配置且≥20 位的超级密码；未配置或过短返回空串（不再回落进程内 uuid，避免误以为可用）。
     */
    public String getSuperPassword() {
        String superPassword = getValue(SUPER_PASSWORD);
        if (StringUtils.isBlank(superPassword)) {
            superPassword = envBean.getSupperPassword();
        }
        if (StringUtils.isBlank(superPassword) || superPassword.length() < 20) {
            return "";
        }
        return superPassword;
    }

    public String getLoggerLevel() {
        String loggerLevel = getValue(LOGGER_LEVEL);
        if (StringUtils.isBlank(loggerLevel)) {
            loggerLevel = envBean.getLoggerLevel();
        }
        if (StringUtils.isBlank(loggerLevel)) {
            loggerLevel = "INFO";
        }
        return loggerLevel;
    }

    public boolean debug() {
        return getBoolean(DEBUG_MODE);
    }

    public List<String> getDefaultRoleKeys() {
        String s = getValue(USER_DEFAULT_ROLE_KEYS);
        List<String> roles = new ArrayList<>();
        if (StringUtils.isNotEmpty(s)) {
            String[] a = s.split(",");
            for (String i : a) {
                i = i.trim();
                if (!roles.contains(i)) {
                    roles.add(i);
                }
            }
        }
        return roles;
    }

    public String getOauth2LoginClientId() {
        return getOauth2LoginClientId(null);
    }

    public String getOauth2LoginClientId(String host) {
        String oa = getValue(LOGIN_AUTHENTICATION);
        if (StringUtils.isNotEmpty(oa)) {
            if (oa.startsWith("oauth2:")) {
                String[] ar = oa.split(":");
                if (ar.length == 2) {
                    return ar[1].trim();
                }
            }
            if (oa.startsWith("shell:")) {
                if (StringUtils.isNotBlank(host)) {
                    return host;
                } else {
                    String[] ar = oa.split(":");
                    if (ar.length == 2) {
                        return ar[1].trim();
                    }
                }
            }
        }
        return oa;
    }

    public boolean currentToken() {
        String current = getValue(TOKEN_GENERATE_STRATEGY);
        return StringUtils.isBlank(current) || "current".equals(current);
    }

    public boolean newToken() {
        String newToken = getValue(TOKEN_GENERATE_STRATEGY);
        return StringUtils.isNotBlank(newToken) || "new".equals(newToken);
    }

    public boolean isSuperPassword(String password) {
        if (!isSuperPasswordEnabled() || StringUtils.isBlank(password)) {
            return false;
        }
        String configured = getSuperPassword();
        return StringUtils.isNotBlank(configured) && configured.length() >= 20
                && Objects.equals(configured, password);
    }

    public boolean isSuperPasswordEnabled() {
        return getSecurityAuthConfig().isSuperPasswordEnabled();
    }

    public boolean isPasswordUpgradeOnLogin() {
        return getSecurityAuthConfig().isPasswordUpgradeOnLogin();
    }

    /**
     * 是否允许自助改密复用当前/历史口令；默认 true（允许）。关闭后走防重用校验。
     */
    public boolean isPasswordReuseAllowed() {
        return getSecurityAuthConfig().isPasswordReuseAllowed();
    }

    public boolean isAllowUserUuidHint() {
        return getSecurityAuthConfig().isAllowUserUuidHint();
    }

    public boolean isCsrfEnforce() {
        return getSecurityAuthConfig().isCsrfEnforce();
    }

    /**
     * 库中尚无行时回落 {@link #seedSecurityAuthConfig()}（吸收历史 yml/Env 或 prod 默认），
     * 避免 Shiro/Filter 在 {@code InitFactory.put} 之前读到空 Java 默认。
     */
    public SecurityAuthConfig getSecurityAuthConfig() {
        if (StringUtils.isBlank(getValue(SECURITY_AUTH_CONFIG))) {
            return seedSecurityAuthConfig();
        }
        SecurityAuthConfig cfg = getConfigObjectValidate(SECURITY_AUTH_CONFIG, SecurityAuthConfig.class);
        return cfg != null ? cfg : seedSecurityAuthConfig();
    }

    @Transactional(rollbackFor = Exception.class)
    public SecurityAuthConfig saveSecurityAuthConfig(SecurityAuthConfig config) {
        SecurityAuthConfig toSave = config == null ? new SecurityAuthConfig() : config;
        List<String> fixes = toSave.validateAndFix();
        for (String fix : fixes) {
            log.debug("[Config validation] {}", fix);
        }
        updateValueByKey(SECURITY_AUTH_CONFIG, GsonConfig.getGson().toJson(toSave));
        return toSave;
    }

    public SecurityHttpProxyConfig getSecurityHttpProxyConfig() {
        if (StringUtils.isBlank(getValue(SECURITY_HTTP_PROXY_CONFIG))) {
            return seedSecurityHttpProxyConfig();
        }
        SecurityHttpProxyConfig cfg = getConfigObjectValidate(SECURITY_HTTP_PROXY_CONFIG, SecurityHttpProxyConfig.class);
        return cfg != null ? cfg : seedSecurityHttpProxyConfig();
    }

    public SecurityOpsConfig getSecurityOpsConfig() {
        ensureOpsGate();
        SecurityOpsConfig snap = opsGateSnapshot;
        // 返回拷贝，避免调用方 mutate 污染 L0
        return copyOpsConfig(snap != null ? snap : seedSecurityOpsConfig());
    }

    /** 管理 IP 校验开关（L0 热路径）。 */
    public boolean isAdminIpEnable() {
        ensureOpsGate();
        return gateAdminIpEnable;
    }

    /** Bean 执行器开关（L0 热路径）。 */
    public boolean isBeanExecuteEnabled() {
        ensureOpsGate();
        return gateBeanExecuteEnabled;
    }

    /** WebShell 开关（L0 热路径）。 */
    public boolean isWebShellEnabled() {
        ensureOpsGate();
        return gateWebShellEnabled;
    }

    @Transactional(rollbackFor = Exception.class)
    public SecurityOpsConfig saveSecurityOpsConfig(SecurityOpsConfig config) {
        SecurityOpsConfig toSave = config == null ? new SecurityOpsConfig() : config;
        List<String> fixes = toSave.validateAndFix();
        for (String fix : fixes) {
            log.debug("[Config validation] {}", fix);
        }
        updateValueByKey(SECURITY_OPS_CONFIG, GsonConfig.getGson().toJson(toSave));
        // updateValueByKey 已 bump epoch；本机按当前 epoch 重装，避免同线程立刻 miss 打 Redis
        installOpsGate(copyOpsConfig(toSave), opsGateEpoch.get());
        return copyOpsConfig(toSave);
    }

    public SecurityOpsCertConfig getSecurityOpsCertConfig() {
        if (StringUtils.isBlank(getValue(SECURITY_OPS_CERT_CONFIG))) {
            return new SecurityOpsCertConfig();
        }
        SecurityOpsCertConfig cfg = getConfigObjectValidate(SECURITY_OPS_CERT_CONFIG, SecurityOpsCertConfig.class);
        return cfg != null ? cfg : new SecurityOpsCertConfig();
    }

    @Transactional(rollbackFor = Exception.class)
    public SecurityOpsCertConfig saveSecurityOpsCertConfig(SecurityOpsCertConfig config) {
        SecurityOpsCertConfig toSave = config == null ? new SecurityOpsCertConfig() : config;
        toSave.validateAndFix();
        updateValueByKey(SECURITY_OPS_CERT_CONFIG, GsonConfig.getGson().toJson(toSave));
        return toSave;
    }

    /**
     * 确保 SECURITY_OPS_CONFIG 门禁 L0 已安装；命中则 O(1)，未命中则回源 L1/L2/L3。
     * 加载中途 epoch 被 bump 时最多重试，避免返回未安装态的旧布尔。
     */
    private void ensureOpsGate() {
        for (int attempt = 0; attempt < 3; attempt++) {
            long epoch = opsGateEpoch.get();
            if (opsGateInstalledEpoch == epoch && opsGateSnapshot != null) {
                return;
            }
            synchronized (opsGateLock) {
                epoch = opsGateEpoch.get();
                if (opsGateInstalledEpoch == epoch && opsGateSnapshot != null) {
                    return;
                }
                SecurityOpsConfig loaded = loadOpsConfigUncached();
                if (opsGateEpoch.get() != epoch) {
                    continue;
                }
                installOpsGate(copyOpsConfig(loaded != null ? loaded : seedSecurityOpsConfig()), epoch);
                return;
            }
        }
    }

    /**
     * 回源加载 ops 配置（L1/L2/L3），禁止读 {@link #opsGateSnapshot}，避免递归。
     * 仅内存 validate，不走 {@link #getConfigObjectValidate} 写回，避免加载路径触发 updateValueByKey。
     */
    private SecurityOpsConfig loadOpsConfigUncached() {
        if (StringUtils.isBlank(getValue(SECURITY_OPS_CONFIG))) {
            return seedSecurityOpsConfig();
        }
        SecurityOpsConfig cfg = getConfigObject(SECURITY_OPS_CONFIG, SecurityOpsConfig.class);
        if (cfg == null) {
            return seedSecurityOpsConfig();
        }
        cfg.validateAndFix();
        return cfg;
    }

    private void installOpsGate(SecurityOpsConfig cfg, long epoch) {
        SecurityOpsConfig snap = cfg != null ? cfg : seedSecurityOpsConfig();
        gateAdminIpEnable = snap.isAdminIpEnable();
        gateBeanExecuteEnabled = snap.isBeanExecuteEnabled();
        gateWebShellEnabled = snap.isWebShellEnabled();
        opsGateSnapshot = snap;
        opsGateInstalledEpoch = epoch;
    }

    private static SecurityOpsConfig copyOpsConfig(SecurityOpsConfig src) {
        SecurityOpsConfig c = new SecurityOpsConfig();
        if (src == null) {
            return c;
        }
        c.setClearToken(src.getClearToken());
        c.setReinitToken(src.getReinitToken());
        c.setBeanExecuteEnabled(src.isBeanExecuteEnabled());
        c.setWebShellEnabled(src.isWebShellEnabled());
        c.setAdminIpEnable(src.isAdminIpEnable());
        return c;
    }

    public SecuritySessionConfig getSecuritySessionConfig() {
        if (StringUtils.isBlank(getValue(SECURITY_SESSION_CONFIG))) {
            return seedSecuritySessionConfig();
        }
        SecuritySessionConfig cfg = getConfigObjectValidate(SECURITY_SESSION_CONFIG, SecuritySessionConfig.class);
        return cfg != null ? cfg : seedSecuritySessionConfig();
    }

    public boolean isSiteDomain(String host) {
        if (StringUtils.isEmpty(host))
            return false;

        String oa = getValue(SITE_DOMAIN);
        if (StringUtils.isEmpty(oa))
            return true;

        String[] ds = oa.split(",");
        for (String d : ds) {
            if (d.startsWith("#"))
                continue;
            if (d.trim().equalsIgnoreCase(host.trim()))
                return true;
        }
        return false;
    }

    public String getDefaultSiteDomains() {
        String siteDomain = envBean.getSiteDomain();
        if (StringUtils.isBlank(siteDomain)) {
            String ip = IPUtils.getIp();
            if (StringUtils.isNotBlank(ip)) {
                siteDomain = ip + "," + Localhost + "," + "127.0.0.1";
            } else {
                siteDomain = Localhost + "," + "127.0.0.1";
            }
        }
        return siteDomain;
    }

    /**
     * 如果设定了多个SiteDomain的情况下，默认使用第一个有效值，作为网站入口访问域名
     *
     * @return siteDomain
     */
    public String getSiteDomain() {
        String oa = getValue(SITE_DOMAIN);
        if (StringUtils.isBlank(oa)) {
            oa = getDefaultSiteDomains();
        }
        if (oa.contains(",")) {
            String[] ds = oa.split(",");
            for (String d : ds) {
                if (d.startsWith("#")) {
                    continue;
                }
                return d.trim();
            }
        }
        return oa;
    }

    /**
     * SITE_DOMAIN 配置中的全部有效域名（跳过 # 前缀项）。
     */
    public List<String> getSiteDomainList() {
        String oa = getValue(SITE_DOMAIN);
        if (StringUtils.isBlank(oa)) {
            oa = getDefaultSiteDomains();
        }
        return HostSessionCookieSupport.parseDomainList(oa);
    }

    @Override
    public boolean isBindDomain(String domain) {
        if (StringUtils.isBlank(domain))
            return false;
        domain = domain.toLowerCase().trim();
        return getBindDomains().contains(domain);
    }

    public List<String> getBindDomains() {
        String oa = getValue(BIND_DOMAIN);
        List<String> list = new ArrayList<>();
        if (StringUtils.isNotBlank(oa)) {
            String[] ds = oa.split(",");
            for (String d : ds) {
                if (d.startsWith("#"))
                    continue;
                list.add(d.trim());
            }
        }
        return list;
    }

    public String getBaseUrl() {
        String site = getSiteDomain();
        if (StringUtils.isBlank(site))
            site = Localhost;
        String scheme = "http://";
        if (isSsl())
            scheme = "https://";
        return scheme + site;
    }

    public void enableSsl() {
        SysConfigEntity entity = getByKey(SITE_SSL);
        entity.setParamValue("true");
        update(entity);
    }

    public void disableSsl() {
        SysConfigEntity entity = getByKey(SITE_SSL);
        entity.setParamValue("false");
        update(entity);
    }

    public String getScheme() {
        return isSsl() ? "https" : "http";
    }

    public boolean isSsl() {
        boolean isSsl = getBoolean(SITE_SSL);
        if (!isSsl)
            isSsl = envBean.isSiteSsl();
        String siteDomain = getSiteDomain();
        //域名为空不是SSL
        if (StringUtils.isBlank(siteDomain) ||
                //localhost不是ssl
                Localhost.equalsIgnoreCase(siteDomain) ||
                //ip地址不是SSL
                IPUtils.isIp(siteDomain) ||
                IPUtils.isIPV6(siteDomain) ||
                !siteDomain.contains("."))
            isSsl = false;
        return isSsl;
    }

    public <T> List<T> getConfigObjectList(String key, Class<?> clazz) {
        String value = getValue(key);
        try {
            if (StringUtils.isNotEmpty(value)) {
                Type type = new ParameterizedTypeImpl(clazz);
                return GsonConfig.getGson().fromJson(value, type);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * 解析 JSON 配置为对象。结果按 key+类型本机缓存；调用方勿原地 mutate 返回对象（改配置请走 updateValueByKey）。
     */
    @SuppressWarnings("unchecked")
    public <T> T getObject(String key, Class<T> clazz) {
        if (StringUtils.isBlank(key) || clazz == null) {
            return newConfigInstance(clazz);
        }
        String cacheKey = jsonCacheKey(key, clazz);
        Object cached = jsonObjectCache.get(cacheKey);
        if (clazz.isInstance(cached)) {
            return (T) cached;
        }
        String value = getValue(key);
        // 空配置不写缓存，避免与 jsonOrNull（空→null）互相污染
        if (StringUtils.isBlank(value)) {
            return newConfigInstance(clazz);
        }
        T parsed = parseObjectFromValue(key, clazz, value);
        if (parsed != null) {
            jsonObjectCache.put(cacheKey, parsed);
        }
        return parsed;
    }

    private <T> T parseObjectFromValue(String key, Class<T> clazz, String value) {
        if (StringUtils.isNotBlank(value)) {
            String encPrefix = encrypt != null && StringUtils.isNotBlank(encrypt.getPrefix()) ? encrypt.getPrefix() : "ENC$v1$";
            boolean looksCipher = value.startsWith(encPrefix);
            if (looksCipher && (encrypt == null || !encrypt.isKeyConfigured())) {
                warnCipherKeyNotReadyOnce(key);
                return newConfigInstance(clazz);
            }
            if (looksCipher) {
                try {
                    value = encrypt.decryptValue(value);
                } catch (Exception e) {
                    log.warn("SysConfig 密文解密失败，回落默认对象 key={} msg={} | 处理：核对 autumn.crypto.field.key 与加密时一致；见 docs/AI_FIELD_ENCRYPT.md §3.2", key, e.getMessage());
                    return newConfigInstance(clazz);
                }
            }
            if (value.startsWith(encPrefix)) {
                log.warn("SysConfig 解密后仍为密文，回落默认对象 key={} | 处理：密钥可能与密文不匹配，在 fieldencrypt 页测试解密或恢复明文后重迁；见 docs/AI_FIELD_ENCRYPT.md §3.2", key);
                return newConfigInstance(clazz);
            }
            try {
                return GsonConfig.getGson().fromJson(value, clazz);
            } catch (Exception e) {
                log.warn("SysConfig JSON 解析失败，回落默认对象 key={} preview={} msg={}", key, StringUtils.abbreviate(value, 48), e.getMessage());
                return newConfigInstance(clazz);
            }
        }
        return newConfigInstance(clazz);
    }

    private void warnCipherKeyNotReadyOnce(String key) {
        if (!cipherKeyNotReadyWarned.add(key)) {
            return;
        }
        // 字段加密写开关未开（默认）：库内残留 ENC$ 时静默回落默认对象，避免开发环境刷屏
        if (encrypt == null || !encrypt.isWriteEncryptEnabled()) {
            if (log.isDebugEnabled()) {
                log.debug("SysConfig 值为密文但字段加密未开启且密钥未就绪，回落默认对象 key={}", key);
            }
            return;
        }
        log.warn("SysConfig 值为密文但字段加密密钥未就绪，回落默认对象 key={} | 处理建议：1) application-dev.yml 配置与加密时相同的 autumn.crypto.field.key/hash-key；2) 确认 Redis 中 {ns}:autumn:field-encrypt:key 存在且 Redis 已认证连通；3) 临时可在 configsecure 将该 key 还原明文后重启。详见 docs/AI_FIELD_ENCRYPT.md §3.2", key);
    }

    private <T> T newConfigInstance(Class<T> clazz) {
        try {
            return clazz.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            throw new AException("获取参数失败");
        }
    }

    public <T> T getConfigObject(String key, Class<T> clazz) {
        return getObject(key, clazz);
    }

    public <T> T getConfigObjectValidate(String key, Class<T> clazz) {
        T config = getConfigObject(key, clazz);
        // 对RSA和AES配置进行校验和修正
        if (config != null) {
            List<String> fixes = null;
            if (RsaConfig.class.isAssignableFrom(clazz) && config instanceof RsaConfig) {
                fixes = ((RsaConfig) config).validateAndFix();
            } else if (AesConfig.class.isAssignableFrom(clazz) && config instanceof AesConfig) {
                fixes = ((AesConfig) config).validateAndFix();
            } else if (RobotQuotaConfig.class.isAssignableFrom(clazz) && config instanceof RobotQuotaConfig) {
                fixes = ((RobotQuotaConfig) config).validateAndFix();
            } else if (AccountAuthConfig.class.isAssignableFrom(clazz) && config instanceof AccountAuthConfig) {
                fixes = ((AccountAuthConfig) config).validateAndFix();
            } else if (SitePortalConfig.class.isAssignableFrom(clazz) && config instanceof SitePortalConfig) {
                fixes = ((SitePortalConfig) config).validateAndFix();
            } else if (SecurityAuthConfig.class.isAssignableFrom(clazz) && config instanceof SecurityAuthConfig) {
                fixes = ((SecurityAuthConfig) config).validateAndFix();
            } else if (SecurityHttpProxyConfig.class.isAssignableFrom(clazz) && config instanceof SecurityHttpProxyConfig) {
                fixes = ((SecurityHttpProxyConfig) config).validateAndFix();
            } else if (SecurityOpsConfig.class.isAssignableFrom(clazz) && config instanceof SecurityOpsConfig) {
                fixes = ((SecurityOpsConfig) config).validateAndFix();
            } else if (SecuritySessionConfig.class.isAssignableFrom(clazz) && config instanceof SecuritySessionConfig) {
                fixes = ((SecuritySessionConfig) config).validateAndFix();
            }
            // 如果配置被修正，记录日志并更新到数据库（库内仍为未解密 ENC$ 时禁止写回，避免用默认对象覆盖密文）
            if (fixes != null && !fixes.isEmpty()) {
                for (String fix : fixes) {
                    log.debug("[Config validation] {}", fix);
                }
                if (readState(key) != ConfigReadState.READABLE || isUnresolvedCipherAtRest(key) || jsonPlainOrNull(key, clazz) == null) {
                    log.warn("SysConfig validation write skipped (value unreadable, cipher at rest, or parse failed) key={}", key);
                } else {
                    String newValue = GsonConfig.getGson().toJson(config);
                    updateValueByKey(key, newValue);
                }
            }
        }
        return config;
    }

    /**
     * 刷新 json_type 配置：保留库中已有字段值，按 Java 类默认值补全缺失字段并写回。
     *
     * @param paramKey 指定 paramKey 时只刷新该项；为空则刷新全部 json_type 配置
     */
    @Transactional(rollbackFor = Exception.class)
    public List<JsonConfigRefreshResult> refreshJsonConfigFields(String paramKey) {
        List<JsonConfigRefreshResult> results = new ArrayList<>();
        if (StringUtils.isNotBlank(paramKey)) {
            SysConfigEntity entity = getByKey(paramKey.trim());
            if (entity == null) {
                JsonConfigRefreshResult missing = new JsonConfigRefreshResult();
                missing.setParamKey(paramKey.trim());
                missing.setMessage("配置不存在");
                results.add(missing);
                return results;
            }
            results.add(refreshJsonConfigEntity(entity));
            return results;
        }
        List<SysConfigEntity> all = list();
        if (all == null || all.isEmpty()) {
            return results;
        }
        for (SysConfigEntity entity : all) {
            if (isJsonTypeConfig(entity)) {
                results.add(refreshJsonConfigEntity(entity));
            }
        }
        return results;
    }

    /**
     * 按当前编辑中的明文 JSON 预览补全结果，不写库。{@code plainValue} 空白时用库中明文。
     */
    public JsonConfigRefreshResult previewJsonConfigFields(Long id, String plainValue) {
        JsonConfigRefreshResult result = new JsonConfigRefreshResult();
        if (id == null) {
            result.setMessage("id 不能为空");
            return result;
        }
        SysConfigEntity entity = getById(id);
        if (entity == null) {
            result.setMessage("配置不存在");
            return result;
        }
        result.setParamKey(entity.getParamKey());
        result.setClassName(entity.getOptions());
        if (!isJsonTypeConfig(entity)) {
            result.setMessage("非 JSON 类型配置，已跳过");
            return result;
        }
        String source = StringUtils.isNotBlank(plainValue) ? plainValue : entity.getParamValue();
        if (isCipherPrefix(source)) {
            result.setMessage("当前值仍是密文，无法刷新");
            return result;
        }
        try {
            MergeResult outcome = JsonTypeConfigRefresher.mergeMissingFields(entity.getOptions(), source);
            result.setAddedFields(outcome.getAddedFields());
            result.setFixes(outcome.getFixes());
            result.setChanged(outcome.isChanged());
            result.setJson(outcome.getJson());
            if (!outcome.getAddedFields().isEmpty())
                result.setMessage("已补全缺失字段，请修改后保存");
            else if (!outcome.getFixes().isEmpty())
                result.setMessage("已校验并修正，请确认后保存");
            else if (outcome.isChanged())
                result.setMessage("已刷新结构，请确认后保存");
            else
                result.setMessage("无需刷新");
        } catch (Exception e) {
            result.setChanged(false);
            result.setJson(null);
            result.setMessage("刷新失败: " + e.getMessage());
            log.warn("Preview json config failed: key={}, class={}, error={}", entity.getParamKey(), entity.getOptions(), e.getMessage());
        }
        return result;
    }

    private JsonConfigRefreshResult refreshJsonConfigEntity(SysConfigEntity entity) {
        JsonConfigRefreshResult result = new JsonConfigRefreshResult();
        result.setParamKey(entity.getParamKey());
        result.setClassName(entity.getOptions());
        if (!isJsonTypeConfig(entity)) {
            result.setMessage("非 JSON 类型配置，已跳过");
            return result;
        }
        boolean cipherAtRest = entity.getId() != null && isParamValueEncryptedAtRest(entity.getId());
        if (isCipherPrefix(entity.getParamValue())) {
            result.setMessage("值为密文且无法解密，已跳过");
            return result;
        }
        try {
            MergeResult outcome = JsonTypeConfigRefresher.mergeMissingFields(entity.getOptions(), entity.getParamValue());
            result.setAddedFields(outcome.getAddedFields());
            result.setFixes(outcome.getFixes());
            if (!outcome.isChanged()) {
                result.setMessage("无需刷新");
                return result;
            }
            entity.setParamValue(outcome.getJson());
            writeRefreshedJson(entity, cipherAtRest);
            result.setChanged(true);
            if (!outcome.getAddedFields().isEmpty())
                result.setMessage("已补全缺失字段");
            else if (!outcome.getFixes().isEmpty())
                result.setMessage("已校验并修正配置");
            else
                result.setMessage("已刷新");
            if (log.isDebugEnabled())
                log.debug("Refreshed json config: key={}, added={}", entity.getParamKey(), outcome.getAddedFields());
        } catch (Exception e) {
            result.setChanged(false);
            result.setMessage("刷新失败: " + e.getMessage());
            log.warn("Refresh json config failed: key={}, class={}, error={}", entity.getParamKey(), entity.getOptions(), e.getMessage());
        }
        return result;
    }

    /**
     * 写回补全后的 JSON，并保持原落库加密态：
     * <ul>
     *   <li>库内明文：跳过写前加密，避免全局写开关开启时「刷新字段」顺带变成 ENC$</li>
     *   <li>库内 ENC$：强制再加密写回，避免写开关关闭时把密文刷成明文</li>
     * </ul>
     */
    private void writeRefreshedJson(SysConfigEntity entity, boolean cipherAtRest) {
        if (!cipherAtRest) {
            FieldEncryptContext.runSkip(() -> update(entity));
            return;
        }
        if (encrypt == null || !encrypt.isKeyConfigured())
            throw new IllegalStateException("库值为密文但密钥未就绪");
        if (encrypt.getFields(SysConfigEntity.class).isEmpty())
            encrypt.registerEntity(SysConfigEntity.class);
        if (encrypt.getFields(SysConfigEntity.class).isEmpty())
            throw new IllegalStateException("paramValue 未登记加密字段，已跳过以免明文覆盖密文");
        String plain = entity.getParamValue();
        FieldEncryptContext.runSkip(() -> {
            encrypt.applyEncryptBeforePersist(entity);
            update(entity);
        });
        // runSkip 期间 restoreAfterWrite 仍会尝试解密；若仍为 ENC$（密钥/读解密异常），缓存改回明文避免业务读到密文
        if (isCipherPrefix(entity.getParamValue())) {
            entity.setParamValue(plain);
            sysConfigRedis.saveOrUpdate(entity);
            if (map != null)
                map.put(entity.getParamKey(), entity);
        }
    }

    static boolean isJsonTypeConfig(SysConfigEntity entity) {
        return JsonTypeConfigRefresher.isJsonTypeConfig(entity == null ? null : entity.getType(), entity == null ? null : entity.getOptions(), json_type);
    }

    public CloudStorageConfig getCloudStorageConfig() {
        if (null == cloudStorageConfig)
            cloudStorageConfig = getConfigObject(CLOUD_STORAGE_CONFIG_KEY, CloudStorageConfig.class);
        return cloudStorageConfig;
    }

    /** 本机配置 map 全量回源数据库；调度周期 5 分钟，缩短直改库后的生效延迟。 */
    @Override
    public void onFiveMinute() {
        List<SysConfigEntity> list = list();
        if (null != list && !list.isEmpty()) {
            Map<String, SysConfigEntity> t = new ConcurrentHashMap<>();
            for (SysConfigEntity sysConfigEntity : list) {
                t.put(sysConfigEntity.getParamKey(), sysConfigEntity);
                if (LOGGER_LEVEL.equalsIgnoreCase(sysConfigEntity.getParamKey())) {
                    if (null == lastLoggerLevel || !lastLoggerLevel.equalsIgnoreCase(sysConfigEntity.getParamValue()))
                        sysLogService.changeLevel(sysConfigEntity.getParamValue(), NULL);
                    lastLoggerLevel = sysConfigEntity.getParamValue();
                }
            }
            map = t;
            clearAllJsonObjectCache();
            cloudStorageConfig = null;
            invalidateOpsGateL0();
            updateCookieDomain();
        }
    }

    /**
     * 判断Handler是否是同一个服务
     *
     * @param handler service handler
     * @return 如果是同一台服务器，返回true,否则返回false
     */
    public boolean isSame(ServiceHandler handler) {
        URI uri = handler.uri();
        String site = getSiteDomain();
        return null == uri || StringUtils.isBlank(site) || StringUtils.isBlank(uri.getHost()) || domainFactory.isSiteBind(uri.getHost());
    }

    /**
     * 刷新 Session Cookie 的 name/domain/maxAge。
     * 不刷新 Secure/SameSite（见 {@code SECURITY_SESSION_CONFIG}）：改该两项须重启节点。
     */
    private void updateCookieDomain() {
        if (null == sessionManager)
            sessionManager = (SessionManager) Config.getBean("sessionManager");
        if (null == sessionManager)
            return;
        if (sessionManager instanceof DefaultWebSessionManager webSessionManager) {
            Cookie cookie = webSessionManager.getSessionIdCookie();
            cookie.setMaxAge(ShiroSessionTimeouts.REMEMBER_ME_COOKIE_MAX_AGE_SEC);
            List<String> siteDomains = getSiteDomainList();
            boolean multiIndependent = HostSessionCookieSupport.hasMultipleIndependentDomains(siteDomains);
            String rootDomain = getClusterRootDomain();
            String siteDomain = getSiteDomain();
            if (multiIndependent) {
                cookie.setName(HostSessionCookieSupport.DEFAULT_COOKIE_NAME);
                cookie.setDomain(null);
                return;
            }
            String name = siteDomain;
            // Rfc6265：Cookie Domain 无前导点（裸根域名即可覆盖子域）
            String domain = HostSessionCookieSupport.normalizeHost(rootDomain);
            if (StringUtils.isNotBlank(domain)) {
                name = domain;
            }
            if (StringUtils.isBlank(name))
                name = HostSessionCookieSupport.DEFAULT_COOKIE_NAME;
            cookie.setName(name);
            if (StringUtils.isNotBlank(domain))
                cookie.setDomain(domain);
            else
                cookie.setDomain(null);
        }
    }

    public void inject(Iterator<String> fields, Class<?> clazz, Field field, Object obj, Object parent, String name, String value) throws IllegalAccessException {
        if (fields.hasNext()) {
            String next = fields.next();
            Field[] declaredFields = clazz.getDeclaredFields();
            for (Field field1 : declaredFields) {
                if (Objects.equals(field1.getName(), next)) {
                    field1.setAccessible(true);
                    inject(fields, field1.getType(), field1, field1.get(obj), obj, next, value);
                    break;
                }
            }
        } else {
            ConfigField configField = field.getDeclaredAnnotation(ConfigField.class);
            if (null != configField && Objects.equals(field.getName(), name)) {
                if (configField.category().getValue().equals(boolean_type)) {
                    field.set(parent, Boolean.valueOf(value));
                } else if (configField.category().getValue().equals(number_type) || configField.category().getValue().equals(InputType.IntegerType.getValue())) {
                    field.set(parent, Integer.parseInt(value));
                } else if (configField.category().getValue().equals(InputType.LongType.getValue())) {
                    field.set(parent, Long.parseLong(value));
                } else if (configField.category().getValue().equals(InputType.FloatType.getValue())) {
                    field.set(parent, Float.parseFloat(value));
                } else if (configField.category().getValue().equals(InputType.DoubleType.getValue())) {
                    field.set(parent, Double.parseDouble(value));
                } else if (configField.category().getValue().equals(InputType.DecimalType.getValue())) {
                    field.set(parent, BigDecimal.valueOf(Double.parseDouble(value)));
                } else
                    field.set(parent, value);
            }
        }
    }

    public boolean isUpdateMenu() {
        return getBoolean(UPDATE_MENU_ON_INIT);
    }

    public boolean isUpdateLanguage() {
        return getBoolean(UPDATE_LANGUAGE_ON_INIT);
    }

    public String getLoadingBrand() {
        SitePortalConfig portal = getSitePortalConfig();
        if (portal.getBranding() != null && StringUtils.isNotBlank(portal.getBranding().getSiteName())) {
            return portal.getBranding().getSiteName().trim();
        }
        return getLoadingTheme().getBrand();
    }

    public SitePortalConfig getSitePortalConfig() {
        SitePortalConfig portalConfig = getConfigObjectValidate(SITE_PORTAL_CONFIG, SitePortalConfig.class);
        return portalConfig == null ? new SitePortalConfig() : portalConfig;
    }

    @Transactional(rollbackFor = Exception.class)
    public SitePortalConfig updateSitePortalConfig(SitePortalConfig config) {
        SitePortalConfig toSave = config == null ? new SitePortalConfig() : config;
        List<String> fixes = toSave.validateAndFix();
        for (String fix : fixes) {
            log.debug("[Config validation] {}", fix);
        }
        updateValueByKey(SITE_PORTAL_CONFIG, GsonConfig.getGson().toJson(toSave));
        return toSave;
    }

    @Transactional(rollbackFor = Exception.class)
    public LoadingTheme updateLoadingTheme(LoadingTheme theme) {
        LoadingTheme toSave = theme == null ? new LoadingTheme() : theme;
        toSave.normalize();
        updateValueByKey(LOADING_THEME, GsonConfig.getGson().toJson(toSave));
        return toSave;
    }

    public AccountAuthConfig getAccountAuthConfig() {
        AccountAuthConfig authConfig = getConfigObjectValidate(ACCOUNT_AUTH_CONFIG, AccountAuthConfig.class);
        return authConfig == null ? new AccountAuthConfig() : authConfig;
    }

    public AuthSiteConfig getAuthSiteConfig() {
        AuthSiteConfig siteConfig = getConfigObjectValidate(AUTH_SITE_CONFIG, AuthSiteConfig.class);
        return siteConfig == null ? new AuthSiteConfig() : siteConfig;
    }

    @Transactional(rollbackFor = Exception.class)
    public AccountAuthConfig updateAccountAuthConfig(AccountAuthConfig config) {
        AccountAuthConfig toSave = config == null ? new AccountAuthConfig() : config;
        List<String> fixes = toSave.validateAndFix();
        for (String fix : fixes) {
            log.debug("[Config validation] {}", fix);
        }
        updateValueByKey(ACCOUNT_AUTH_CONFIG, GsonConfig.getGson().toJson(toSave));
        return toSave;
    }

    public boolean isRegisterEnabled() {
        return getAccountAuthConfig().isRegisterEnabled();
    }

    public boolean isForgotPasswordEnabled() {
        return getAccountAuthConfig().isForgotPasswordEnabled();
    }

    public String getLoadingAccent() {
        return getLoadingTheme().getAccent();
    }

    public String getLoadingLogoUrl() {
        return getLoadingTheme().getLogoUrl();
    }

    public LoadingTheme getLoadingTheme() {
        ConfigReadState state = readState(LOADING_THEME);
        if (state == ConfigReadState.UNREADABLE) {
            LoadingTheme fallback = new LoadingTheme();
            fallback.normalize();
            return fallback;
        }
        LoadingTheme theme = state == ConfigReadState.READABLE
                ? jsonPlainOrNull(LOADING_THEME, LoadingTheme.class)
                : null;
        if (theme == null) {
            if (state == ConfigReadState.READABLE && StringUtils.isNotBlank(getValue(LOADING_THEME))) {
                // 明文在但 JSON 坏了：只内存降级，禁止用默认主题覆盖
                theme = new LoadingTheme();
                theme.normalize();
                return theme;
            }
            theme = new LoadingTheme();
        }
        theme.normalize();

        String current = getValue(LOADING_THEME);
        String normalized = GsonConfig.getGson().toJson(theme);
        if (!CrudGuard.writable()) {
            return theme;
        }
        if (state == ConfigReadState.MISSING) {
            put(new String[][]{{LOADING_THEME, normalized, "1", "加载页主题配置（品牌、主色、图标）", loadingConfig, json_type, LoadingTheme.class.getName()}});
            return theme;
        }
        if (state == ConfigReadState.READABLE && (StringUtils.isBlank(current) || !Objects.equals(current, normalized))) {
            updateValueByKey(LOADING_THEME, normalized);
        }
        return theme;
    }

    public String[] getNoneSuffix() {
        String v = getValue(NONE_SUFFIX_VIEW);
        if (StringUtils.isNotBlank(v)) {
            return v.split("[,，;；:： ]");
        }
        return null;
    }

    @Override
    @Order(0)
    public boolean isAllowed(HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {
        String host = httpServletRequest.getHeader("host");
        if (null != host && host.contains(":"))
            host = host.split(":")[0];
        return domainFactory.isSiteBind(host);
    }

    private static class ParameterizedTypeImpl implements ParameterizedType {
        Class<?> clazz;

        public ParameterizedTypeImpl(Class<?> clz) {
            clazz = clz;
        }

        @Override
        public Type[] getActualTypeArguments() {
            return new Type[]{clazz};
        }

        @Override
        public Type getRawType() {
            return List.class;
        }

        @Override
        public Type getOwnerType() {
            return null;
        }
    }
}
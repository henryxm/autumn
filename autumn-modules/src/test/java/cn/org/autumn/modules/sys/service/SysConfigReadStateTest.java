package cn.org.autumn.modules.sys.service;

import cn.org.autumn.crypto.FieldEncryptService;
import cn.org.autumn.model.RsaConfig;
import cn.org.autumn.modules.sys.dao.SysConfigDao;
import cn.org.autumn.modules.sys.entity.LoadingTheme;
import cn.org.autumn.modules.sys.entity.SysConfigEntity;
import cn.org.autumn.modules.sys.redis.SysConfigRedis;
import cn.org.autumn.table.SysConfigSchemaGate;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class SysConfigReadStateTest {

    private SysConfigService service;
    private SysConfigDao dao;
    private AtomicReference<SysConfigEntity> dbRow;
    private SysConfigSchemaGate gate;

    @BeforeEach
    public void setUp() {
        service = new SysConfigService();
        dao = mock(SysConfigDao.class);
        dbRow = new AtomicReference<>();
        gate = new SysConfigSchemaGate();
        gate.markSchemaReady();

        FieldEncryptService encrypt = mock(FieldEncryptService.class);
        when(encrypt.onRead(any(SysConfigEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(encrypt.getPrefix()).thenReturn("ENC$v1$");
        when(encrypt.needsRestore(anyString())).thenReturn(false);
        when(encrypt.decryptValue(anyString())).thenAnswer(inv -> inv.getArgument(0));

        when(dao.hasKey(anyString())).thenAnswer(inv -> {
            SysConfigEntity row = dbRow.get();
            return row != null && inv.getArgument(0).equals(row.getParamKey()) ? 1 : 0;
        });
        when(dao.queryByKey(anyString())).thenAnswer(inv -> {
            SysConfigEntity row = dbRow.get();
            if (row == null || !inv.getArgument(0).equals(row.getParamKey())) {
                return null;
            }
            return copy(row);
        });
        when(dao.updateMetadataByKey(anyString(), any(), any(), any(), any(), anyBoolean(), any(), any())).thenReturn(1);
        when(dao.updateValueByKey(anyString(), anyString())).thenAnswer(inv -> {
            SysConfigEntity row = dbRow.get();
            if (row != null) {
                row.setParamValue(inv.getArgument(1));
            }
            return 1;
        });

        SysConfigRedis redis = mock(SysConfigRedis.class);
        ReflectionTestUtils.setField(service, "baseMapper", dao);
        ReflectionTestUtils.setField(service, "schemaGate", gate);
        ReflectionTestUtils.setField(service, "encrypt", encrypt);
        ReflectionTestUtils.setField(service, "sysConfigRedis", redis);
        ReflectionTestUtils.setField(service, "map", new ConcurrentHashMap<String, SysConfigEntity>());
    }

    @Test
    public void missingWhenSchemaReadyAndNoRow() {
        Assertions.assertEquals(SysConfigService.ConfigReadState.MISSING, service.readState("NO_SUCH"));
        Assertions.assertTrue(service.canSeed("NO_SUCH"));
        Assertions.assertNull(service.plainOrNull("NO_SUCH"));
    }

    @Test
    public void unreadableWhenSchemaNotReady() {
        gate.resetForTests();
        Assertions.assertEquals(SysConfigService.ConfigReadState.UNREADABLE, service.readState("ANY"));
        Assertions.assertFalse(service.canSeed("ANY"));
    }

    @Test
    public void unreadableWhenCipherCannotDecrypt() {
        dbRow.set(row("SECRET", "ENC$v1$cipher-blob"));
        Assertions.assertEquals(SysConfigService.ConfigReadState.UNREADABLE, service.readState("SECRET"));
        Assertions.assertNull(service.plainOrNull("SECRET"));
        Assertions.assertNull(service.jsonPlainOrNull("SECRET", LoadingTheme.class));
    }

    @Test
    public void emptyPlainIsReadable() {
        dbRow.set(row("BLANK", ""));
        Assertions.assertEquals(SysConfigService.ConfigReadState.READABLE, service.readState("BLANK"));
        Assertions.assertEquals("", service.plainOrNull("BLANK"));
    }

    @Test
    public void jsonPlainOrNullParsesReadableJson() {
        dbRow.set(row(SysConfigService.LOADING_THEME, "{\"brand\":\"ProdBrand\",\"accent\":\"#112233\",\"logoUrl\":\"\"}"));
        LoadingTheme theme = service.jsonPlainOrNull(SysConfigService.LOADING_THEME, LoadingTheme.class);
        Assertions.assertNotNull(theme);
        Assertions.assertEquals("ProdBrand", theme.getBrand());
    }

    @Test
    public void loadingThemeUnreadableDoesNotWrite() {
        dbRow.set(row(SysConfigService.LOADING_THEME, "ENC$v1$cipher-blob"));
        LoadingTheme theme = service.getLoadingTheme();
        Assertions.assertEquals("Autumn Platform", theme.getBrand());
        verify(dao, never()).updateValueByKey(eq(SysConfigService.LOADING_THEME), anyString());
        verify(dao, never()).insert(any(SysConfigEntity.class));
        Assertions.assertEquals("ENC$v1$cipher-blob", dbRow.get().getParamValue());
    }

    @Test
    public void validationWriteSkippedWhenUnreadable() {
        dbRow.set(row(SysConfigService.RSA_CONFIG, "ENC$v1$cipher-blob"));
        service.getConfigObjectValidate(SysConfigService.RSA_CONFIG, RsaConfig.class);
        verify(dao, never()).updateValueByKey(eq(SysConfigService.RSA_CONFIG), anyString());
        Assertions.assertEquals("ENC$v1$cipher-blob", dbRow.get().getParamValue());
    }

    @Test
    public void putNowMetadataUpdateDoesNotRewriteParamValue() {
        SysConfigEntity existing = row("META_KEY", "ENC$v1$keep-cipher");
        existing.setRemark("old");
        existing.setCategory("old_cat");
        existing.setType("string");
        existing.setOptions("");
        dbRow.set(existing);

        service.putNow(new String[][]{
                {"META_KEY", "default-should-not-write", "1", "new-remark", "sys_config", "json", "cn.example.Cfg"}
        });

        verify(dao).updateMetadataByKey(eq("META_KEY"), eq("new-remark"), eq("sys_config"), eq("json"), eq("cn.example.Cfg"), eq(false), any(), any());
        verify(dao, never()).updateValueByKey(anyString(), anyString());
        Assertions.assertEquals("ENC$v1$keep-cipher", dbRow.get().getParamValue());
    }

    private static SysConfigEntity row(String key, String value) {
        SysConfigEntity e = new SysConfigEntity();
        e.setId(1L);
        e.setParamKey(key);
        e.setParamValue(value);
        e.setStatus(1);
        return e;
    }

    private static SysConfigEntity copy(SysConfigEntity row) {
        SysConfigEntity copy = new SysConfigEntity();
        copy.setId(row.getId());
        copy.setParamKey(row.getParamKey());
        copy.setParamValue(row.getParamValue());
        copy.setStatus(row.getStatus());
        copy.setRemark(row.getRemark());
        copy.setCategory(row.getCategory());
        copy.setType(row.getType());
        copy.setOptions(row.getOptions());
        copy.setReadonly(row.isReadonly());
        return copy;
    }
}

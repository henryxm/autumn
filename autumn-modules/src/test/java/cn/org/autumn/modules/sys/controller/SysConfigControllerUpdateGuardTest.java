package cn.org.autumn.modules.sys.controller;

import cn.org.autumn.modules.sys.entity.SysConfigEntity;
import cn.org.autumn.modules.sys.service.SysConfigService;
import cn.org.autumn.utils.R;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class SysConfigControllerUpdateGuardTest {

    @Test
    public void jsonFieldUpdateRejectedWhenUnreadable() {
        SysConfigService sysConfigService = mock(SysConfigService.class);
        SysConfigController controller = new SysConfigController();
        ReflectionTestUtils.setField(controller, "sysConfigService", sysConfigService);

        SysConfigEntity stored = new SysConfigEntity();
        stored.setId(9L);
        stored.setParamKey("CONSOLE_SETTING");
        stored.setType(SysConfigService.json_type);
        stored.setOptions("cn.org.autumn.modules.sys.entity.LoadingTheme");
        stored.setParamValue("ENC$v1$cipher");
        when(sysConfigService.getByKey("CONSOLE_SETTING")).thenReturn(stored);
        when(sysConfigService.readState("CONSOLE_SETTING")).thenReturn(SysConfigService.ConfigReadState.UNREADABLE);

        SysConfigEntity req = new SysConfigEntity();
        req.setParamKey("CONSOLE_SETTING");
        req.setFieldName("brand");
        req.setParamValue("Hacked");

        R r = controller.update(req);
        Assertions.assertNotEquals(0, r.get("code"));
        verify(sysConfigService, never()).update(any(SysConfigEntity.class));
    }
}

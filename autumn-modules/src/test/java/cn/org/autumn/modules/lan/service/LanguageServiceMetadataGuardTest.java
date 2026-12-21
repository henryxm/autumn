package cn.org.autumn.modules.lan.service;

import cn.org.autumn.modules.lan.entity.LanguageMetadata;
import cn.org.autumn.modules.sys.service.SysConfigService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class LanguageServiceMetadataGuardTest {

    @Test
    public void unreadableMetadataDoesNotRewrite() {
        SysConfigService sysConfigService = mock(SysConfigService.class);
        LanguageService languageService = new LanguageService();
        ReflectionTestUtils.setField(languageService, "sysConfigService", sysConfigService);

        when(sysConfigService.getConfigObjectList(LanguageService.MULTIPLE_LANGUAGE_CONFIG_KEY, LanguageMetadata.class)).thenReturn(null);
        when(sysConfigService.readState(LanguageService.MULTIPLE_LANGUAGE_CONFIG_KEY))
                .thenReturn(SysConfigService.ConfigReadState.UNREADABLE);

        Assertions.assertFalse(languageService.getLanguageMetadata().isEmpty());
        verify(sysConfigService, never()).updateValueByKey(eq(LanguageService.MULTIPLE_LANGUAGE_CONFIG_KEY), anyString());
        verify(sysConfigService, never()).put(any());
    }
}

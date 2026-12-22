package cn.org.autumn.modules.oauth.oauth2.support;

import org.apache.commons.lang3.StringUtils;
import org.apache.oltu.oauth2.common.message.types.GrantType;

/**
 * 兼容旧客户端取 Token：Neice SDK 等只传 client_id / client_secret，不传 grant_type。
 * 缺省按 client_credentials 处理；显式传入的授权类型保持原样。
 */
public final class OAuthLegacyTokenSupport {

    private OAuthLegacyTokenSupport() {
    }

    public static String resolveGrantType(String grantType) {
        if (StringUtils.isBlank(grantType))
            return GrantType.CLIENT_CREDENTIALS.toString();
        return grantType.trim();
    }
}

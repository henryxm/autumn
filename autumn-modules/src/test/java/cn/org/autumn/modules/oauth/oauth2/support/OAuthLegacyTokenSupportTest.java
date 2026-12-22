package cn.org.autumn.modules.oauth.oauth2.support;

import org.apache.oltu.oauth2.common.message.types.GrantType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OAuthLegacyTokenSupportTest {

    @Test
    void missingGrantTypeDefaultsToClientCredentials() {
        assertEquals(GrantType.CLIENT_CREDENTIALS.toString(), OAuthLegacyTokenSupport.resolveGrantType(null));
        assertEquals(GrantType.CLIENT_CREDENTIALS.toString(), OAuthLegacyTokenSupport.resolveGrantType(""));
        assertEquals(GrantType.CLIENT_CREDENTIALS.toString(), OAuthLegacyTokenSupport.resolveGrantType("  "));
    }

    @Test
    void explicitGrantTypeKept() {
        assertEquals(GrantType.CLIENT_CREDENTIALS.toString(), OAuthLegacyTokenSupport.resolveGrantType("client_credentials"));
        assertEquals(GrantType.PASSWORD.toString(), OAuthLegacyTokenSupport.resolveGrantType("password"));
        assertEquals("authorization_code", OAuthLegacyTokenSupport.resolveGrantType(" authorization_code "));
    }
}

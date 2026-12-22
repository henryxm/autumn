package cn.org.autumn.modules.oauth.service;

import cn.org.autumn.modules.oauth.dao.ClientDetailsDao;
import cn.org.autumn.modules.oauth.entity.ClientDetailsEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientDetailsSecretBindTest {

    private ClientDetailsService clientDetailsService;
    private ClientDetailsDao clientDetailsDao;

    @BeforeEach
    void setUp() {
        clientDetailsService = new ClientDetailsService();
        clientDetailsDao = Mockito.mock(ClientDetailsDao.class);
        ReflectionTestUtils.setField(clientDetailsService, "baseMapper", clientDetailsDao);
    }

    @Test
    void matchingClientSecretAccepted() {
        ClientDetailsEntity client = new ClientDetailsEntity();
        client.setClientId("cid-1");
        client.setClientSecret("secret-1");
        Mockito.when(clientDetailsDao.findByClientId("cid-1")).thenReturn(client);
        assertTrue(clientDetailsService.acceptsClientSecret("cid-1", "secret-1"));
    }

    @Test
    void mismatchedClientSecretRejected() {
        ClientDetailsEntity client = new ClientDetailsEntity();
        client.setClientId("cid-1");
        client.setClientSecret("secret-1");
        Mockito.when(clientDetailsDao.findByClientId("cid-1")).thenReturn(client);
        assertFalse(clientDetailsService.acceptsClientSecret("cid-1", "other-secret"));
        assertFalse(clientDetailsService.acceptsClientSecret("cid-1", ""));
        assertFalse(clientDetailsService.acceptsClientSecret("missing", "secret-1"));
    }
}

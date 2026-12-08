package dev.ioza.kingdom.tavern.emissary.infrastructure.heartbeat;

import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import dev.ioza.kingdom.contracts.TavernManifest;
import dev.ioza.kingdom.tavern.emissary.application.EmissaryService;
import dev.ioza.kingdom.tavern.emissary.domain.TavernManifestFactory;

class TavernShutdownTest {
    @Test
    void shutdownUnregistersOwnInstanceAndBlocksFurtherHeartbeats() {
        var factory = mock(TavernManifestFactory.class);
        var service = mock(EmissaryService.class);
        var manifest = mock(TavernManifest.class);
        when(manifest.instanceId()).thenReturn("talos-instance");
        when(factory.create()).thenReturn(manifest);
        var heartbeat = new TavernHeartbeat(factory, service,
                new MockEnvironment().withProperty("local.server.port", "80"));
        ReflectionTestUtils.invokeMethod(heartbeat, "heartbeat");
        heartbeat.stop();
        ReflectionTestUtils.invokeMethod(heartbeat, "heartbeat");
        var order = inOrder(service);
        order.verify(service).register(manifest);
        order.verify(service).unregister("talos-instance");
        verifyNoMoreInteractions(service);
    }

    @Test
    void shutdownBeforeFirstRegistrationDoesNotSendInvalidDelete() {
        var service = mock(EmissaryService.class);
        new TavernHeartbeat(mock(TavernManifestFactory.class), service, new MockEnvironment()).stop();
        verifyNoInteractions(service);
    }
}

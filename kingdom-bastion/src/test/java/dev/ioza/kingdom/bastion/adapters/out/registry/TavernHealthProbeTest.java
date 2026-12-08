package dev.ioza.kingdom.bastion.adapters.out.registry;

import static org.junit.jupiter.api.Assertions.*;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;
import dev.ioza.kingdom.contracts.TavernManifest;
import reactor.netty.http.server.HttpServer;

class TavernHealthProbeTest {
    @Test
    void probeRecognizesProtectedEndpointServerFailureAndStoppedContainer() {
        var server = HttpServer.create().host("127.0.0.1").port(0)
                .route(routes -> routes.get("/health", (request, response) -> response.status(401).send())
                        .get("/broken", (request, response) -> response.status(503).send()))
                .bindNow();
        var probe = new TavernHealthProbe();
        URI target = URI.create("http://127.0.0.1:" + server.port());
        try {
            assertEquals(true, probe.reachable(manifest(target, "/health")).block());
            assertEquals(false, probe.reachable(manifest(target, "/broken")).block());
        } finally {
            server.disposeNow();
        }
        assertEquals(false, probe.reachable(manifest(target, "/health")).block());
    }

    private TavernManifest manifest(URI target, String path) {
        return new TavernManifest("test", "test-1", target, path, "1", null, List.of(), List.of(), List.of());
    }
}

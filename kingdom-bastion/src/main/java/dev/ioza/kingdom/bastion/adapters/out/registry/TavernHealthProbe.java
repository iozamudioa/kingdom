package dev.ioza.kingdom.bastion.adapters.out.registry;

import java.time.Duration;
import org.springframework.stereotype.Component;
import dev.ioza.kingdom.contracts.TavernManifest;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class TavernHealthProbe {
    private final HttpClient client = HttpClient.newConnection()
            .resolver(spec -> spec.cacheMinTimeToLive(Duration.ZERO)
                    .cacheMaxTimeToLive(Duration.ofSeconds(5)).cacheNegativeTimeToLive(Duration.ZERO))
            .responseTimeout(Duration.ofSeconds(3));

    public Mono<Boolean> reachable(TavernManifest manifest) {
        return Mono.defer(() -> {
            String path = manifest.healthPath();
            String uri = UriComponentsBuilder.fromUri(manifest.target())
                    .replacePath(path == null || path.isBlank() ? "/" : path)
                    .replaceQuery(null).fragment(null).build().toUriString();
            // A protected health endpoint may return 401/403. It still proves that
            // the target exists; DNS, connection, timeout and server failures do not.
            return client.get().uri(uri).responseSingle((response, body) ->
                    body.thenReturn(response.status().code() < 500));
        }).timeout(Duration.ofSeconds(4)).onErrorReturn(false);
    }
}

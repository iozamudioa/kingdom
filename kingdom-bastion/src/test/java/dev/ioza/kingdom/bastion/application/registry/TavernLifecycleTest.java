package dev.ioza.kingdom.bastion.application.registry;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import dev.ioza.kingdom.bastion.adapters.out.registry.*;
import dev.ioza.kingdom.bastion.adapters.out.mongo.repositories.TavernDefinitionMongoRepository;
import dev.ioza.kingdom.bastion.domain.model.registry.TavernDefinition;
import dev.ioza.kingdom.bastion.domain.ports.out.*;
import dev.ioza.kingdom.contracts.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

class TavernLifecycleTest {
    private final InMemoryTavernRegistry registry = new InMemoryTavernRegistry();
    private final TavernPersistencePort persistence = mock(TavernPersistencePort.class);
    private final GatewayRoutesPort routes = mock(GatewayRoutesPort.class);
    private final TavernDefinitionMongoRepository definitions = mock(TavernDefinitionMongoRepository.class);
    private final TavernHealthProbe health = mock(TavernHealthProbe.class);
    private final TavernDefinition definition = new TavernDefinition("talos", "talos.ioza.dev", "/**",
            "/talos", List.of(TavernAccess.KNIGHT), List.of(), List.of(), true);

    private TavernManifest instance(String id, int seconds) {
        return new TavernManifest("talos", id, URI.create("http://" + id + ":80"), "/health", "1",
                Instant.parse("2026-12-08T00:00:00Z").plusSeconds(seconds), List.of(),
                List.of(TavernRoutePredicate.domain("talos.ioza.dev"), TavernRoutePredicate.path("/**"),
                        new TavernRoutePredicate("Context", "/talos")), List.of(), "talos", definition.allowedAccess());
    }

    private LoadTavernsService service(TavernManifest... manifests) {
        when(persistence.findAll()).thenReturn(Flux.fromArray(manifests));
        when(definitions.findById("talos")).thenReturn(Mono.just(definition));
        return new LoadTavernsService(persistence, registry, routes, definitions, health);
    }

    @Test
    void deadReplicaIsRetiredAfterTwoFailuresAndRecoveryRestoresIt() {
        var old = instance("old", 0);
        var active = instance("active", 1);
        registry.save(old);
        registry.save(active);
        when(health.reachable(old)).thenReturn(Mono.just(false));
        when(health.reachable(active)).thenReturn(Mono.just(true));
        var service = service(old, active);
        service.reconcile().block();
        assertTrue(registry.exists("old"));
        service.reconcile().block();
        assertFalse(registry.exists("old"));
        assertEquals("active", registry.resolve("talos.ioza.dev", "/events").orElseThrow().tavern().instanceId());
        assertEquals("active", registry.resolve("bastion.ioza.dev", "/talos/events").orElseThrow().tavern().instanceId());
        when(health.reachable(old)).thenReturn(Mono.just(true));
        service.reconcile().block();
        assertTrue(registry.exists("old"));
        verify(routes, times(2)).refresh();
    }

    @Test
    void startupDoesNotRestoreDeadInstancesAndLeaseExpiryRemovesOldRoutes() {
        var dead = instance("dead", 0);
        when(health.reachable(dead)).thenReturn(Mono.just(false));
        var service = service(dead);
        service.reconcile().block();
        assertEquals(0, registry.count());
        registry.save(instance("expired", 0));
        when(persistence.findAll()).thenReturn(Flux.empty());
        service.reconcile().block();
        assertEquals(0, registry.count());
        verify(routes).refresh();
    }

    @Test
    void shutdownDeletesOnlyItsInstanceAndDoesNotResurrectItDuringScan() {
        var old = instance("old", 0);
        var other = instance("other", 1);
        registry.save(old);
        registry.save(other);
        Sinks.One<Boolean> pending = Sinks.one();
        when(health.reachable(old)).thenReturn(pending.asMono());
        when(health.reachable(other)).thenReturn(Mono.just(true));
        var reconciliation = service(old, other).reconcile().toFuture();
        when(persistence.delete("old")).thenReturn(Mono.empty());
        var registrations = new RegisterTavernService(registry, persistence, routes, definitions, health);
        registrations.unregister("old").block();
        pending.tryEmitValue(true);
        reconciliation.join();
        assertFalse(registry.exists("old"));
        assertTrue(registry.exists("other"));
        registrations.unregister("old").block();
        verify(routes).refresh();
        verify(persistence, times(2)).delete("old");
    }
}

package dev.ioza.kingdom.bastion.application.registry;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Set;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Objects;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import dev.ioza.kingdom.bastion.adapters.out.registry.TavernHealthProbe;
import reactor.core.publisher.Mono;
import dev.ioza.kingdom.bastion.adapters.out.mongo.repositories.TavernDefinitionMongoRepository;
import dev.ioza.kingdom.bastion.domain.model.registry.TavernDefinition;
import dev.ioza.kingdom.contracts.TavernManifest;
import dev.ioza.kingdom.bastion.adapters.out.registry.TavernPathRules;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import dev.ioza.kingdom.bastion.domain.ports.out.GatewayRoutesPort;
import dev.ioza.kingdom.bastion.domain.ports.out.TavernPersistencePort;
import dev.ioza.kingdom.bastion.domain.ports.out.TavernRegistryPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class LoadTavernsService {
    private final TavernPersistencePort persistence;
    private final TavernRegistryPort registry;
    private final GatewayRoutesPort routes;
    private final TavernDefinitionMongoRepository definitions;
    private final TavernHealthProbe health;
    private final AtomicBoolean running = new AtomicBoolean();
    private final Map<String, Integer> failures = new ConcurrentHashMap<>();

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(fixedDelayString = "${kingdom.registry.refresh-ms:15000}", initialDelayString = "${kingdom.registry.refresh-ms:15000}")
    public void restore() {
        if (!running.compareAndSet(false, true)) return;
        reconcile().doFinally(signal -> running.set(false)).subscribe(
                ignored -> {}, ex -> log.error("Unable to reconcile taverns from MongoDB", ex));
    }

    public Mono<Void> reconcile() {
        return Mono.defer(() -> {
            long revision = registry.revision();
            return persistence.findAll()
                    .flatMap(manifest -> definitions.findById(manifest.tavernId())
                            .filter(def -> approved(manifest, def))
                            .flatMap(def -> health.reachable(manifest))
                            .filter(up -> {
                                if (up) {
                                    failures.remove(manifest.instanceId());
                                    return true;
                                }
                                return failures.merge(manifest.instanceId(), 1, Integer::sum) < 2
                                        && registry.exists(manifest.instanceId());
                            }).map(up -> manifest), 8)
                    .collectList().doOnNext(active -> applySnapshot(active, revision)).then();
        });
    }

    private void applySnapshot(List<TavernManifest> active, long revision) {
        synchronized (registry) {
            // A registration or deletion during this scan makes its results stale.
            if (registry.revision() != revision) return;
            Set<String> ids = new HashSet<>();
            boolean changed = false;
            for (TavernManifest manifest : active) {
                ids.add(manifest.instanceId());
                if (!Objects.equals(registry.find(manifest.instanceId()).orElse(null), manifest)) {
                    registry.save(manifest);
                    changed = true;
                }
            }
            for (TavernManifest existing : List.copyOf(registry.findAll())) {
                if (!ids.contains(existing.instanceId())) {
                    registry.remove(existing.instanceId());
                    changed = true;
                    log.info("Retired unavailable or expired tavern instance {}", existing.instanceId());
                }
            }
            failures.keySet().removeIf(id -> !ids.contains(id) && !registry.exists(id));
            if (changed) routes.refresh();
        }
    }

    private boolean approved(TavernManifest manifest, TavernDefinition definition) {
        return definition.enabled()
                && definition.domain().equalsIgnoreCase(TavernPathRules.domain(manifest))
                && definition.domainPath().equals(TavernPathRules.domainPath(manifest))
                && definition.context().equals(TavernPathRules.context(manifest))
                && definition.allowedAccess().equals(manifest.allowedAccess())
                && definition.capabilities().equals(manifest.capabilities())
                && definition.publicPaths().equals(manifest.publicPaths());
    }
}

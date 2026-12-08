package dev.ioza.kingdom.bastion.adapters.out.registry;

import java.util.Collection;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import dev.ioza.kingdom.bastion.domain.ports.out.TavernRegistryPort;
import dev.ioza.kingdom.contracts.TavernManifest;

public class InMemoryTavernRegistry implements TavernRegistryPort {
    private final Map<String, TavernManifest> taverns = new ConcurrentHashMap<>();
    private long revision;

    @Override public synchronized void save(TavernManifest tavern) { taverns.put(tavern.instanceId(), tavern); revision++; }
    @Override public Optional<TavernManifest> find(String instanceId) { return Optional.ofNullable(taverns.get(instanceId)); }
    @Override public Collection<TavernManifest> findAll() { return taverns.values(); }
    @Override public synchronized void remove(String instanceId) { taverns.remove(instanceId); revision++; }
    @Override public boolean exists(String instanceId) { return taverns.containsKey(instanceId); }
    @Override public long count() { return taverns.size(); }
    @Override public synchronized long revision() { return revision; }

    @Override
    public Optional<TavernResolution> resolve(String host, String path) {
        String normalizedHost = normalizeHost(host);
        if ("bastion.ioza.dev".equalsIgnoreCase(normalizedHost)) {
            return taverns.values().stream()
                    .filter(tavern -> TavernPathRules.matchesContext(tavern, path))
                    .max(Comparator.<TavernManifest>comparingInt(tavern -> TavernPathRules.context(tavern).length())
                            .thenComparing(TavernManifest::startedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                            .thenComparing(TavernManifest::instanceId))
                    .map(tavern -> new TavernResolution(tavern, TavernPathRules.removeContext(path, tavern)));
        }
        return taverns.values().stream()
                .filter(tavern -> TavernPathRules.domain(tavern).equalsIgnoreCase(normalizedHost)
                        && TavernPathRules.matchesPattern(TavernPathRules.domainPath(tavern), path))
                .max(Comparator.<TavernManifest>comparingInt(tavern -> TavernPathRules.domainPath(tavern).length())
                        .thenComparing(TavernManifest::startedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(TavernManifest::instanceId))
                .map(tavern -> new TavernResolution(tavern, path));
    }

    private String normalizeHost(String host) {
        if (host == null) return "";
        int index = host.indexOf(':');
        return index >= 0 ? host.substring(0, index) : host;
    }
}

package dev.ioza.kingdom.tavern.emissary.infrastructure.heartbeat;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.core.env.Environment;
import dev.ioza.kingdom.contracts.TavernManifest;
import dev.ioza.kingdom.tavern.emissary.application.EmissaryService;
import dev.ioza.kingdom.tavern.emissary.domain.TavernManifestFactory;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

public class TavernHeartbeat {

    private static final Logger log = Logger.getLogger(TavernHeartbeat.class.getName());

    private final TavernManifestFactory manifestFactory;
    private final EmissaryService emissaryService;
    private final Environment environment;

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    private volatile boolean registered;
    private volatile String instanceId;
    private volatile boolean stopping;

    public TavernHeartbeat(TavernManifestFactory manifestFactory, EmissaryService emissaryService,
            Environment environment) {

        this.manifestFactory = manifestFactory;
        this.emissaryService = emissaryService;
        this.environment = environment;
    }

    @PostConstruct
    public void start() {

        long interval = environment.getProperty("kingdom.tavern.emissary.registration.interval-seconds", Long.class, 3600L);
        long initialDelay = environment.getProperty("kingdom.tavern.emissary.registration.initial-delay-seconds", Long.class, 5L);
        if (interval <= 0 || initialDelay < 0) {
            throw new IllegalArgumentException("Invalid tavern registration interval");
        }
        scheduler.scheduleWithFixedDelay(this::heartbeat, initialDelay, interval, TimeUnit.SECONDS);

    }

    @PreDestroy
    public synchronized void stop() {

        scheduler.shutdownNow();
        stopping = true;
        if (instanceId != null) {
            try {
                emissaryService.unregister(instanceId);
                log.info("Tavern instance unregistered: " + instanceId);
            } catch (Exception ex) {
                log.log(Level.WARNING, "Unable to unregister tavern; Bastion will detect its absence", ex);
            }
        }

    }

    private synchronized void heartbeat() {

        if (stopping) return;

        try {

            int port = Integer.parseInt(environment.getProperty("local.server.port"));

            manifestFactory.initialize(port);

            TavernManifest manifest = manifestFactory.create();
            instanceId = manifest.instanceId();

            log.info("Registering ... " + manifest.toString());

            emissaryService.register(manifest);

            if (!registered) {
                log.info("Tavern registered successfully.");
            }

            registered = true;

        } catch (Exception ex) {

            if (registered) {
                log.warning("Connection with Bastion lost.");
            }

            registered = false;

            log.log(Level.FINE, "Unable to register tavern. Will retry automatically.", ex);

        }

    }

}

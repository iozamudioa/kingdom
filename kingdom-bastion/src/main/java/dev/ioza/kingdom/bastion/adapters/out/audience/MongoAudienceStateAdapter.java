package dev.ioza.kingdom.bastion.adapters.out.audience;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;
import dev.ioza.kingdom.bastion.domain.ports.out.AudienceStatePort;
import reactor.core.publisher.Mono;

@Component
public class MongoAudienceStateAdapter implements AudienceStatePort {
    private final ReactiveMongoTemplate mongo;
    private final Duration ttl;
    private final Clock clock;
    private final Mono<Void> index;

    @Autowired
    public MongoAudienceStateAdapter(ReactiveMongoTemplate mongo,
            @Value("${kingdom.audience.state-ttl:PT10M}") Duration ttl) {
        this(mongo, ttl, Clock.systemUTC());
    }

    MongoAudienceStateAdapter(ReactiveMongoTemplate mongo, Duration ttl, Clock clock) {
        if (ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("Audience state TTL must be positive");
        }
        this.mongo = mongo;
        this.ttl = ttl;
        this.clock = clock;
        this.index = Mono.defer(() -> mongo.indexOps(AudienceStateDocument.class)
                .createIndex(new Index().on("expiresAt", Sort.Direction.ASC).expire(Duration.ZERO)))
                .then().cache();
    }

    @Override
    public Mono<String> create(String returnTo) {
        return index.then(Mono.defer(() -> mongo.insert(new AudienceStateDocument(
                UUID.randomUUID().toString(), returnTo, clock.instant().plus(ttl)))))
                .map(AudienceStateDocument::id);
    }

    @Override
    public Mono<String> consume(String state) {
        if (state == null || !state.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) {
            return Mono.empty();
        }
        // Atomic consumption prevents replay across instances. TTL cleanup is asynchronous,
        // so the query must also enforce expiration itself.
        return Mono.defer(() -> mongo.findAndRemove(Query.query(Criteria.where("_id").is(state)
                .and("expiresAt").gt(clock.instant())), AudienceStateDocument.class))
                .map(AudienceStateDocument::returnTo);
    }
}

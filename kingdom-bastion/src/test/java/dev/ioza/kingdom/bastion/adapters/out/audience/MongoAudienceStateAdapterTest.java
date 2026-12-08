package dev.ioza.kingdom.bastion.adapters.out.audience;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.time.*;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.index.ReactiveIndexOperations;
import org.springframework.data.mongodb.core.query.Query;
import reactor.core.publisher.Mono;

class MongoAudienceStateAdapterTest {
    @Test
    void survivesAdapterReplacementRejectsReplayAndExpiredStates() {
        var mongo = mock(ReactiveMongoTemplate.class);
        var indexes = mock(ReactiveIndexOperations.class);
        when(mongo.indexOps(AudienceStateDocument.class)).thenReturn(indexes);
        when(indexes.createIndex(any())).thenReturn(Mono.just("expiresAt_1"));
        var documents = new ConcurrentHashMap<String, AudienceStateDocument>();
        when(mongo.insert(any(AudienceStateDocument.class))).thenAnswer(invocation -> {
            AudienceStateDocument doc = invocation.getArgument(0);
            documents.put(doc.id(), doc);
            return Mono.just(doc);
        });
        when(mongo.findAndRemove(any(Query.class), eq(AudienceStateDocument.class)))
                .thenAnswer(invocation -> Mono.defer(() -> {
                    Query query = invocation.getArgument(0);
                    var filter = query.getQueryObject();
                    String id = filter.getString("_id");
                    Instant cutoff = (Instant) ((org.bson.Document) filter.get("expiresAt")).get("$gt");
                    AudienceStateDocument doc = documents.get(id);
                    return doc != null && doc.expiresAt().isAfter(cutoff)
                            && documents.remove(id, doc) ? Mono.just(doc) : Mono.empty();
                }));
        var now = Instant.parse("2026-12-08T08:00:00Z");
        var first = new MongoAudienceStateAdapter(mongo, Duration.ofMinutes(10), Clock.fixed(now, ZoneOffset.UTC));
        String state = first.create("https://talos.ioza.dev/").block();
        var replacement = new MongoAudienceStateAdapter(mongo, Duration.ofMinutes(10), Clock.fixed(now, ZoneOffset.UTC));
        assertEquals("https://talos.ioza.dev/", replacement.consume(state).block());
        assertNull(first.consume(state).block());
        String expired = first.create("https://bank.ioza.dev/").block();
        var later = new MongoAudienceStateAdapter(mongo, Duration.ofMinutes(10),
                Clock.fixed(now.plusSeconds(600), ZoneOffset.UTC));
        assertNull(later.consume(expired).block());
        assertTrue(documents.containsKey(expired)); // Rejected even before Mongo's TTL cleanup.
        assertNull(first.consume(null).block());
        assertNull(first.consume("invalid").block());
    }
}

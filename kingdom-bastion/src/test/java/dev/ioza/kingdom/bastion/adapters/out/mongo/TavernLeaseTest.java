package dev.ioza.kingdom.bastion.adapters.out.mongo;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import dev.ioza.kingdom.bastion.adapters.out.mongo.repositories.TavernMongoRepository;
import reactor.core.publisher.Flux;

class TavernLeaseTest {
    @Test
    void restorationAndRegistrationPolicyOnlyReadRecentHeartbeats() {
        var repository = mock(TavernMongoRepository.class);
        when(repository.findByLastSeenAtAfter(any())).thenReturn(Flux.empty());
        Instant before = Instant.now().minusSeconds(7200);
        new TavernMongoAdapter(repository).findAll().collectList().block();
        var cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(repository).findByLastSeenAtAfter(cutoff.capture());
        assertFalse(cutoff.getValue().isBefore(before));
        assertTrue(cutoff.getValue().isBefore(before.plusSeconds(5)));
        verify(repository, never()).findAll();
    }
}

package dev.ioza.kingdom.bastion.adapters.in.rest.audience;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.reactive.server.WebTestClient;
import dev.ioza.kingdom.bastion.application.audience.callback.*;
import dev.ioza.kingdom.bastion.domain.model.realm.InvalidAudienceStateException;
import dev.ioza.kingdom.bastion.domain.ports.in.*;
import dev.ioza.kingdom.bastion.domain.ports.out.*;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class AudienceRecoveryTest {
    @Test
    void invalidCallbackDoesNotAuthenticateOrCreateSession() {
        var states = mock(AudienceStatePort.class);
        var realm = mock(RealmPort.class);
        var sessions = mock(KnightSessionPort.class);
        var passports = mock(KingdomPassportPort.class);
        when(states.consume("expired")).thenReturn(Mono.empty());
        var service = new AudienceCallbackService(states, realm, sessions, passports);
        StepVerifier.create(service.callback(new AudienceCallbackCommand("secret-code", "expired")))
                .expectError(InvalidAudienceStateException.class).verify();
        verifyNoInteractions(realm, sessions, passports);
    }

    @Test
    void invalidStateReturnsRecoveryPageWithoutCookieOrLeakingCallback() {
        var callback = mock(AudienceCallbackUseCase.class);
        when(callback.callback(any())).thenReturn(Mono.error(new InvalidAudienceStateException()));
        WebTestClient.bindToController(new AudienceController(mock(AudienceUseCase.class), callback))
                .build().get().uri("/audience/callback?code=secret-code&state=expired")
                .exchange().expectStatus().isBadRequest()
                .expectHeader().valueEquals("Cache-Control", "no-store")
                .expectHeader().doesNotExist("Set-Cookie")
                .expectBody(String.class).value(body -> {
                    org.junit.jupiter.api.Assertions.assertTrue(body.contains("Volver a Talos"));
                    org.junit.jupiter.api.Assertions.assertFalse(body.contains("secret-code"));
                });
    }
}

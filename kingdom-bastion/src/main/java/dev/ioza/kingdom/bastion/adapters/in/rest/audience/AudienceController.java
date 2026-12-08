package dev.ioza.kingdom.bastion.adapters.in.rest.audience;

import org.springframework.stereotype.Controller;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ExceptionHandler;
import dev.ioza.kingdom.bastion.domain.model.realm.InvalidAudienceStateException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ServerWebExchange;
import dev.ioza.kingdom.bastion.adapters.in.rest.common.Responses;
import dev.ioza.kingdom.bastion.application.audience.AudienceCommand;
import dev.ioza.kingdom.bastion.application.audience.callback.AudienceCallbackCommand;
import dev.ioza.kingdom.bastion.domain.ports.in.AudienceCallbackUseCase;
import dev.ioza.kingdom.bastion.domain.ports.in.AudienceUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

@Controller
@RequestMapping("/audience")
@RequiredArgsConstructor
@Slf4j
public class AudienceController {

    private final AudienceUseCase audienceUseCase;
    private final AudienceCallbackUseCase audienceCallbackUseCase;

    @GetMapping
    public Mono<Void> audience(@RequestParam String returnTo, ServerWebExchange exchange) {

        return audienceUseCase.audience(new AudienceCommand(returnTo))
                .flatMap(result -> Responses.redirect(exchange, result.location()));

    }

    @GetMapping("/callback")
    public Mono<Void> callback(@RequestParam String code, @RequestParam String state,
            ServerWebExchange exchange) {
        return audienceCallbackUseCase.callback(new AudienceCallbackCommand(code, state)).flatMap(
                result -> Responses.redirect(exchange, result.returnTo(), result.cookie()));

    }

    @ExceptionHandler(InvalidAudienceStateException.class)
    public ResponseEntity<String> invalidState() {
        return ResponseEntity.badRequest().contentType(MediaType.TEXT_HTML)
                .header("Cache-Control", "no-store")
                .body("""
                        <!doctype html><html lang="es"><meta charset="utf-8">
                        <meta name="viewport" content="width=device-width, initial-scale=1">
                        <title>Audience · Inicia de nuevo</title>
                        <main><h1>Este intento de acceso ya no es válido</h1>
                        <p>Expiró o ya fue utilizado. Vuelve a tu aplicación para iniciar sesión de nuevo.</p>
                        <p><a href="https://talos.ioza.dev/">Volver a Talos</a> ·
                        <a href="https://bank.ioza.dev/">Volver a Bank</a></p></main></html>
                        """);
    }

}

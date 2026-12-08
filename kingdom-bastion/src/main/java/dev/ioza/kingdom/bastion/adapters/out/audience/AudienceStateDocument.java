package dev.ioza.kingdom.bastion.adapters.out.audience;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("kingdom_audience_states")
public record AudienceStateDocument(@Id String id, String returnTo, Instant expiresAt) {}

package webapp.trade;

import java.time.Instant;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;

/** Canonical F06 read representations. Monetary values and versions preserve decimal precision. */
public final class TradeViews {
    private TradeViews() { }
    public record CardOffer(int cardId, int cardArtId, int quantity) { }
    public record Offer(List<CardOffer> cards, String scaglie) { }
    public record AnnouncementView(int id, int publisherId, Instant createdAt, Instant expiresAt,
            String status, boolean isPrivate, boolean isNegotiable, Offer originalPublisherOffer,
            Offer originalResponderOffer, Integer negotiationId) { }
    public record NegotiationView(int id, int announcementId, int publisherId, int responderId,
            boolean isPrivate, boolean isNegotiable, Instant expiresAt, String announcementStatus,
            String offerVersion, Offer publisherOffer, Offer responderOffer,
            boolean publisherAccepted, boolean responderAccepted) { }
    public record CompletedTradeView(int id, int announcementId, int publisherId, int responderId,
            boolean isPrivate, Instant completedAt, Offer publisherOffer, Offer responderOffer) { }
    public record TradeActionResult(AnnouncementView announcement, NegotiationView negotiation, CompletedTradeView trade) { }
    public record TradeAvailabilityView(String cobaltShards, String reservedCobaltShards,
            String availableCobaltShards, Instant asOf) { }
    public record TradableCardView(int cardId, int cardArtId, String artCode, String imageUrl,
            String name, int availableQuantity,
            @JsonInclude(JsonInclude.Include.NON_NULL) Integer ownedReplica,
            @JsonInclude(JsonInclude.Include.NON_NULL) Integer tradableReplica,
            @JsonInclude(JsonInclude.Include.NON_NULL) Integer reservedQuantity) { }
    public record Page<T>(List<T> items, int page, int size, int totalElements, int totalPages) { }
}

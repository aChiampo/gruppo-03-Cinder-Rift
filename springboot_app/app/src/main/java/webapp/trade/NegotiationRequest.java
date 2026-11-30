package webapp.trade;

import tools.jackson.databind.JsonNode;
import static webapp.trade.CreateAnnouncementRequest.*;
import static webapp.trade.TradeViews.*;

/** Strict bodies for the four negotiation mutations; versions never pass through floating point. */
final class NegotiationRequest {
    private NegotiationRequest() { }

    record Proposal(Offer publisherOffer, Offer responderOffer) { }
    record Start(String mode, Proposal proposal) { }
    record Replacement(long version, Proposal proposal) { }

    static Start start(JsonNode body) {
        object(body, "mode", "proposal");
        var mode = required(body, "mode");
        if (!mode.isString()) throw invalid();
        if (!java.util.Set.of("START", "ACCEPT", "COUNTEROFFER").contains(mode.asString())) throw validation();
        if (!body.has("proposal")) throw validation();
        var proposal = body.get("proposal");
        boolean counter = mode.asString().equals("COUNTEROFFER");
        if (counter == proposal.isNull()) throw validation();
        return new Start(mode.asString(), counter ? proposal(proposal) : null);
    }

    static Replacement replacement(JsonNode body) {
        object(body, "expectedOfferVersion", "publisherOffer", "responderOffer");
        return new Replacement(version(required(body, "expectedOfferVersion")),
                new Proposal(offer(required(body, "publisherOffer")), offer(required(body, "responderOffer"))));
    }

    static long expectedVersion(JsonNode body) {
        object(body, "expectedOfferVersion");
        return version(required(body, "expectedOfferVersion"));
    }

    private static Proposal proposal(JsonNode node) {
        object(node, "publisherOffer", "responderOffer");
        return new Proposal(offer(required(node, "publisherOffer")), offer(required(node, "responderOffer")));
    }

    private static long version(JsonNode node) {
        if (!node.isString()) throw invalid();
        if (!node.asString().matches("[1-9][0-9]{0,18}")) throw validation();
        try { return Long.parseLong(node.asString()); }
        catch (NumberFormatException failure) { throw validation(); }
    }
}

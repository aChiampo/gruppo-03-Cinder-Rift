package webapp.trade;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import webapp.deck.CardArtworkKey;
import static webapp.trade.TradeViews.*;

/** Strict HTTP parsing: no scalar coercion or client-controlled lifecycle fields. */
record CreateAnnouncementRequest(boolean isPrivate, boolean isNegotiable, Integer recipientId,
        Offer publisherOffer, Offer responderOffer) {
    static CreateAnnouncementRequest parse(JsonNode body) {
        object(body, "isPrivate", "isNegotiable", "recipientId", "publisherOffer", "responderOffer");
        boolean privateOffer = bool(required(body, "isPrivate"));
        boolean negotiable = bool(required(body, "isNegotiable"));
        if (!body.has("recipientId")) throw validation();
        JsonNode recipient = body.get("recipientId");
        Integer recipientId = recipient.isNull() ? null : integer(recipient, Integer.MAX_VALUE);
        if (privateOffer != (recipientId != null)) throw validation();
        return new CreateAnnouncementRequest(privateOffer, negotiable, recipientId,
                offer(required(body, "publisherOffer")), offer(required(body, "responderOffer")));
    }

    private static Offer offer(JsonNode node) {
        object(node, "cards", "scaglie");
        JsonNode cards = required(node, "cards"), scaglie = required(node, "scaglie");
        if (!cards.isArray() || !scaglie.isString()) throw invalid();
        if (cards.size() > 30) throw validation();
        String amount = scaglie.asString();
        if (!amount.matches("0|[1-9][0-9]{0,9}")) throw validation();
        if (Long.parseLong(amount) > Integer.MAX_VALUE) throw validation();
        var result = new ArrayList<CardOffer>();
        var unique = new HashSet<CardArtworkKey>();
        for (var card : cards) {
            object(card, "cardId", "cardArtId", "quantity");
            int id = integer(required(card, "cardId"), Integer.MAX_VALUE);
            int art = integer(required(card, "cardArtId"), Integer.MAX_VALUE);
            int quantity = integer(required(card, "quantity"), 99);
            if (!unique.add(new CardArtworkKey(id, art))) throw validation();
            result.add(new CardOffer(id, art, quantity));
        }
        return new Offer(java.util.List.copyOf(result), amount);
    }

    private static void object(JsonNode node, String... allowed) {
        if (node == null || !node.isObject()) throw invalid();
        Set<String> names = Set.of(allowed);
        for (String name : node.propertyNames()) if (!names.contains(name)) throw invalid();
    }

    private static JsonNode required(JsonNode node, String name) {
        JsonNode value = node.get(name);
        if (value == null || value.isNull()) throw validation();
        return value;
    }

    private static boolean bool(JsonNode node) {
        if (!node.isBoolean()) throw invalid();
        return node.asBoolean();
    }

    private static int integer(JsonNode node, int maximum) {
        if (!node.isIntegralNumber()) throw invalid();
        if (!node.canConvertToInt() || node.asInt() < 1 || node.asInt() > maximum) throw validation();
        return node.asInt();
    }

    static TradeFailure invalid() {
        return new TradeFailure(400, "INVALID_REQUEST", "The request has an invalid representation.");
    }

    static TradeFailure validation() {
        return new TradeFailure(422, "VALIDATION_FAILED", "The announcement fields or card variants are invalid.");
    }
}

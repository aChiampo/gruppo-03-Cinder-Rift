package webapp.collection;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/** Only the stored tradable quantity can be set; ownership and owner identity are server-controlled. */
record UpdateTradableReplicaRequest(int tradableReplica) {
    static UpdateTradableReplicaRequest parse(JsonNode body) {
        if (body == null || !body.isObject() || body.size() != 1 || !body.has("tradableReplica")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Supply only tradableReplica.");
        }
        var quantity = body.get("tradableReplica");
        if (quantity == null || !quantity.isIntegralNumber()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tradableReplica must be an integer.");
        }
        if (!quantity.canConvertToInt() || quantity.asInt() < 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "tradableReplica must be a nonnegative int.");
        }
        return new UpdateTradableReplicaRequest(quantity.asInt());
    }
}

package webapp.trade;

import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import webapp.auth.UserProfile;
import tools.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import static webapp.trade.TradeViews.*;

/** Canonical F06 reads and transactional announcement/negotiation mutations. */
@RestController
@PreAuthorize("hasAnyRole('USER', 'ADMIN')")
@Tag(name = "Trades", description = "F06 announcements, negotiations, history and availability")
@SecurityRequirement(name = "bearerAuth")
public class TradeController extends TradeExceptionHandler {
    private final TradeReadService reads;
    private final AnnouncementService announcements;
    private final NegotiationService negotiations;
    public TradeController(TradeReadService reads, AnnouncementService announcements, NegotiationService negotiations) {
        this.reads = reads;
        this.announcements = announcements;
        this.negotiations = negotiations;
    }
    @PostMapping("/api/announcements")
    ResponseEntity<TradeActionResult> create(@AuthenticationPrincipal UserProfile user, @RequestBody JsonNode body,
            @RequestParam MultiValueMap<String, String> query) {
        new TradeQuery(query);
        var result = announcements.create(user.id(), body);
        return ResponseEntity.created(URI.create("/api/announcements/" + result.announcement().id())).body(result);
    }
    @PostMapping("/api/announcements/{announceId}/cancellations")
    TradeActionResult cancel(@AuthenticationPrincipal UserProfile user, @PathVariable String announceId,
            @RequestBody(required = false) byte[] body, @RequestParam MultiValueMap<String, String> query) {
        new TradeQuery(query);
        if (body != null && body.length > 0) throw CreateAnnouncementRequest.invalid();
        return announcements.cancel(user.id(), TradeQuery.path(announceId));
    }
    @PostMapping("/api/announcements/{announceId}/negotiations")
    ResponseEntity<TradeActionResult> start(@AuthenticationPrincipal UserProfile user, @PathVariable String announceId,
            @RequestBody JsonNode body, @RequestParam MultiValueMap<String, String> query) {
        new TradeQuery(query);
        var result = negotiations.start(user.id(), TradeQuery.path(announceId), body);
        String location = result.trade() == null ? "/api/negotiations/" + result.negotiation().id() : "/api/trades/" + result.trade().id();
        return ResponseEntity.created(URI.create(location)).body(result);
    }
    @PutMapping("/api/negotiations/{negotiationId}/offers/current")
    TradeActionResult replace(@AuthenticationPrincipal UserProfile user, @PathVariable String negotiationId,
            @RequestBody JsonNode body, @RequestParam MultiValueMap<String, String> query) {
        new TradeQuery(query);
        return negotiations.replace(user.id(), TradeQuery.path(negotiationId), body);
    }
    @PostMapping("/api/negotiations/{negotiationId}/acceptances")
    TradeActionResult accept(@AuthenticationPrincipal UserProfile user, @PathVariable String negotiationId,
            @RequestBody JsonNode body, @RequestParam MultiValueMap<String, String> query) {
        new TradeQuery(query);
        return negotiations.accept(user.id(), TradeQuery.path(negotiationId), body);
    }
    @PostMapping("/api/negotiations/{negotiationId}/rejections")
    TradeActionResult reject(@AuthenticationPrincipal UserProfile user, @PathVariable String negotiationId,
            @RequestBody JsonNode body, @RequestParam MultiValueMap<String, String> query) {
        new TradeQuery(query);
        return negotiations.reject(user.id(), TradeQuery.path(negotiationId), body);
    }
    @GetMapping("/api/announcements")
    Page<AnnouncementView> announcements(@AuthenticationPrincipal UserProfile user, @RequestParam MultiValueMap<String, String> query) {
        return reads.announcements(user.id(), query);
    }
    @GetMapping("/api/announcements/{announceId}")
    AnnouncementView announcement(@AuthenticationPrincipal UserProfile user, @PathVariable String announceId, @RequestParam MultiValueMap<String, String> query) {
        new TradeQuery(query);
        return reads.announcement(user.id(), TradeQuery.path(announceId));
    }
    @GetMapping("/api/negotiations")
    Page<NegotiationView> negotiations(@AuthenticationPrincipal UserProfile user, @RequestParam MultiValueMap<String, String> query) {
        return reads.negotiations(user.id(), query);
    }
    @GetMapping("/api/negotiations/{negotiationId}")
    NegotiationView negotiation(@AuthenticationPrincipal UserProfile user, @PathVariable String negotiationId, @RequestParam MultiValueMap<String, String> query) {
        new TradeQuery(query);
        return reads.negotiation(user.id(), TradeQuery.path(negotiationId));
    }
    @GetMapping("/api/trades")
    Page<CompletedTradeView> trades(@AuthenticationPrincipal UserProfile user, @RequestParam MultiValueMap<String, String> query) {
        return reads.trades(user.id(), query);
    }
    @GetMapping("/api/trades/{tradeId}")
    CompletedTradeView trade(@AuthenticationPrincipal UserProfile user, @PathVariable String tradeId, @RequestParam MultiValueMap<String, String> query) {
        new TradeQuery(query);
        return reads.trade(user.id(), TradeQuery.path(tradeId));
    }
    @GetMapping("/api/users/{userId}/tradable-cards")
    Page<TradableCardView> cards(@AuthenticationPrincipal UserProfile user, @PathVariable String userId, @RequestParam MultiValueMap<String, String> query) {
        return reads.cards(user.id(), TradeQuery.path(userId), query);
    }
    @GetMapping("/api/users/me/trade-availability")
    TradeAvailabilityView availability(@AuthenticationPrincipal UserProfile user, @RequestParam MultiValueMap<String, String> query) {
        new TradeQuery(query);
        return reads.availability(user.id());
    }
}

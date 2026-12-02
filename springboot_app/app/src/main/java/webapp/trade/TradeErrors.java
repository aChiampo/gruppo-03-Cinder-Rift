package webapp.trade;

import java.io.IOException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

/** The same Problem Details envelope is used by MVC and the Bearer security filters. */
public final class TradeErrors {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private TradeErrors() { }
    public static boolean matches(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.matches("/api/(announcements|negotiations|trades)(/.*)?")
                || path.matches("/api/users/[^/]+/tradable-cards")
                || path.equals("/api/users/me/trade-availability");
    }
    static Problem problem(int status, String code, String detail, HttpServletRequest request) {
        return new Problem("about:blank", HttpStatus.valueOf(status).getReasonPhrase(), status,
                detail, request.getRequestURI(), code);
    }
    public static void write(HttpServletRequest request, HttpServletResponse response, int status) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        if (status == 401) response.setHeader("WWW-Authenticate", "Bearer");
        response.getWriter().write(JSON.writeValueAsString(problem(status,
                status == 401 ? "UNAUTHORIZED" : "FORBIDDEN",
                status == 401 ? "Authentication is required." : "The operation is not permitted.", request)));
    }
    public record Problem(String type, String title, int status, String detail, String instance, String code) { }
}

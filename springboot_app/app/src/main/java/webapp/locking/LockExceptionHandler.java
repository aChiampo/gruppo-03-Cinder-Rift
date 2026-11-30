package webapp.locking;

import java.net.URI;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Common contention response; feature-specific errors retain their own handlers. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LockExceptionHandler {
    @ExceptionHandler(webapp.economy.EconomyFailure.class)
    public ResponseEntity<ProblemDetail> economy(webapp.economy.EconomyFailure failure, HttpServletRequest request) {
        var problem = ProblemDetail.forStatusAndDetail(org.springframework.http.HttpStatusCode.valueOf(failure.status()),
                failure.getMessage());
        problem.setProperty("code", failure.code());
        failure.properties().forEach(problem::setProperty);
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(failure.status()).body(problem);
    }

    @ExceptionHandler(LockUnavailable.class)
    public ResponseEntity<ProblemDetail> unavailable(LockUnavailable failure, HttpServletRequest request) {
        var problem = ProblemDetail.forStatusAndDetail(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, failure.getMessage());
        problem.setProperty("code", "TEMPORARILY_UNAVAILABLE");
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(503).body(problem);
    }

    @ExceptionHandler({org.springframework.dao.DataAccessException.class, org.springframework.transaction.TransactionException.class})
    public ResponseEntity<ProblemDetail> database(RuntimeException failure,
                                                HttpServletRequest request) {
        if (TransactionLocks.conflict(failure)
                || failure instanceof org.springframework.dao.TransientDataAccessException
                || failure instanceof org.springframework.dao.DataAccessResourceFailureException) {
            return unavailable(new LockUnavailable(), request);
        }
        var problem = ProblemDetail.forStatusAndDetail(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR, "The operation could not be completed.");
        problem.setProperty("code", "INTERNAL_ERROR");
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(500).body(problem);
    }
}

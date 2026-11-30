package webapp.trade;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.transaction.TransactionException;
import webapp.economy.EconomyFailure;
import webapp.locking.TransactionLocks;

/** Local MVC handlers take precedence over shared economy advice, preserving every F06 problem field. */
public abstract class TradeExceptionHandler {
    @ExceptionHandler(TradeFailure.class)
    ResponseEntity<TradeErrors.Problem> expected(TradeFailure e, HttpServletRequest request) {
        return response(e.status, e.code, e.getMessage(), request);
    }
    @ExceptionHandler(EconomyFailure.class)
    ResponseEntity<TradeErrors.Problem> economy(EconomyFailure e, HttpServletRequest request) {
        return response(e.status(), e.code(), e.getMessage(), request);
    }
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<TradeErrors.Problem> denied(HttpServletRequest request) {
        return response(403, "FORBIDDEN", "The operation is not permitted.", request);
    }
    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ResponseEntity<TradeErrors.Problem> database(RuntimeException failure, HttpServletRequest request) {
        if (TransactionLocks.conflict(failure) || failure instanceof TransientDataAccessException
                || failure instanceof DataAccessResourceFailureException) {
            return response(503, "TEMPORARILY_UNAVAILABLE", "The service is temporarily unavailable.", request);
        }
        return unexpected(request);
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<TradeErrors.Problem> unexpected(HttpServletRequest request) {
        return response(500, "INTERNAL_ERROR", "The request could not be completed.", request);
    }
    private static ResponseEntity<TradeErrors.Problem> response(int status, String code, String detail, HttpServletRequest request) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(TradeErrors.problem(status, code, detail, request));
    }
}

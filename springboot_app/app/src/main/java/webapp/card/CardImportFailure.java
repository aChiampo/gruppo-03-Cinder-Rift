package webapp.card;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** A safe CSV error with a logical record number (the header is record one). */
public class CardImportFailure extends ResponseStatusException {
    public CardImportFailure(HttpStatus status, Integer record, String field, String detail) {
        super(status, (record == null ? "" : "CSV record " + record + ": ")
                + (field == null ? "" : field + ": ") + detail);
        if (record != null) getBody().setProperty("record", record);
        if (field != null) getBody().setProperty("field", field);
    }
}

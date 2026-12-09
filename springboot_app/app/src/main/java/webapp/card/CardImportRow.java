package webapp.card;

/** A parsed card and its position for validation diagnostics. */
public record CardImportRow(int record, CardWriteRequest card) {
}

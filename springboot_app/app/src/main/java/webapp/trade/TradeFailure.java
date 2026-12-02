package webapp.trade;

final class TradeFailure extends RuntimeException {
    final int status;
    final String code;
    TradeFailure(int status, String code, String detail) {
        super(detail);
        this.status = status;
        this.code = code;
    }
    static TradeFailure query() { return new TradeFailure(400, "INVALID_QUERY", "The query parameters are invalid."); }
}

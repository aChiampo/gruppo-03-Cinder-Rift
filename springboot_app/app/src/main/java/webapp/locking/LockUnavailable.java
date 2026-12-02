package webapp.locking;

/** A failed nonblocking acquisition always aborts the caller's transaction. */
public class LockUnavailable extends RuntimeException {
    public LockUnavailable() { super("The operation is temporarily unavailable."); }
    public LockUnavailable(Throwable cause) { super("The operation is temporarily unavailable.", cause); }
}

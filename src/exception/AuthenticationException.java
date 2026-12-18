package exception;

/** A failed login uses the same message for unknown IDs and incorrect passwords. */
public final class AuthenticationException extends Exception {
    private static final long serialVersionUID = 1L;

    public AuthenticationException() {
        super("Login failed.");
    }
}

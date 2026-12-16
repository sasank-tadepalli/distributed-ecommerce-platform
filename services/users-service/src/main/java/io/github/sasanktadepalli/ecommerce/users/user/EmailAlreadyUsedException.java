package io.github.sasanktadepalli.ecommerce.users.user;

public class EmailAlreadyUsedException extends RuntimeException {
    public EmailAlreadyUsedException(Throwable cause) {
        super("Email is already in use", cause);
    }
}

package com.museotek.box.application.authorization;

/** Only a platform admin can do this. Maps to 403 in GlobalExceptionHandler. */
public class PlatformAdminRequiredException extends RuntimeException {
    public PlatformAdminRequiredException(String message) {
        super(message);
    }
}

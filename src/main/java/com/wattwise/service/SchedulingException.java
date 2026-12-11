package com.wattwise.service;

/**
 * Exception thrown when appliance scheduling preferences are invalid or cannot
 * be satisfied under time-window or exclusivity constraints.
 */
public class SchedulingException extends IllegalArgumentException {

    public SchedulingException(String message) {
        super(message);
    }

    public SchedulingException(String message, Throwable cause) {
        super(message, cause);
    }
}

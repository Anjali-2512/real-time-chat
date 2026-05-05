package com.ecommerce.chat;

import org.springframework.messaging.MessagingException;

public class UnauthorizedStompConnectionException extends MessagingException {

    public UnauthorizedStompConnectionException(String message) {
        super(message);
    }
}

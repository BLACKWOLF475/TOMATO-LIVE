package com.tomato.live.common.config;

public class AuthenticationFailureException extends RuntimeException {
    public AuthenticationFailureException(){super("Invalid email or password");}
}

package com.tomato.live.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
@Profile("prod")
public class ProductionSecretCheck {
    public ProductionSecretCheck(@Value("${tomato.jwt-secret:}") String jwt,@Value("${tomato.payment-webhook-secret:}") String payment){
        validate("JWT_SECRET",jwt); validate("PAYMENT_WEBHOOK_SECRET",payment);
    }
    private void validate(String name,String value){if(value==null||value.getBytes(StandardCharsets.UTF_8).length<32||value.toLowerCase().contains("development")||value.toLowerCase().contains("change-me"))throw new IllegalStateException(name+" must be set to a non-placeholder secret of at least 32 bytes in prod");}
}

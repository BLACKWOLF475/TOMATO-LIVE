package com.tomato.live.payment;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService payments; private final com.tomato.live.delivery.DeliveryService delivery;
    public PaymentController(PaymentService payments,com.tomato.live.delivery.DeliveryService delivery){this.payments=payments;this.delivery=delivery;}
    @PostMapping("/webhook") public PaymentService.Result webhook(@RequestHeader("X-Webhook-Event-Id") String event,
            @RequestHeader("X-Webhook-Timestamp") String timestamp,@RequestHeader("X-Webhook-Signature") String signature,@RequestBody String raw){return payments.webhook(event,timestamp,signature,raw);}
    @GetMapping("/orders/{id}") @PreAuthorize("hasAnyRole('CUSTOMER','ADMIN')")
    public Map<String,String> status(@PathVariable UUID id,Authentication auth){var o=delivery.getOrder(id,UUID.fromString(auth.getName()),auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN")));return Map.of("status",o.paymentStatus());}
}

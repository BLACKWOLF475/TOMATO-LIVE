package com.tomato.live.tracking;

import com.tomato.live.delivery.DeliveryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class TrackingController {
    private final DeliveryService delivery; private final TrackingHub hub;
    public TrackingController(DeliveryService delivery,TrackingHub hub){this.delivery=delivery;this.hub=hub;}
    @GetMapping("/{id}/track") @PreAuthorize("hasAnyRole('CUSTOMER','ADMIN')")
    public SseEmitter stream(@PathVariable UUID id,Authentication auth){var snapshot=delivery.tracking(id,UUID.fromString(auth.getName()),auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN")));return hub.subscribe(id,snapshot);}
    @GetMapping("/{id}/track/snapshot") @PreAuthorize("hasAnyRole('CUSTOMER','ADMIN')")
    public Object snapshot(@PathVariable UUID id,Authentication auth){return delivery.tracking(id,UUID.fromString(auth.getName()),auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN")));}
}

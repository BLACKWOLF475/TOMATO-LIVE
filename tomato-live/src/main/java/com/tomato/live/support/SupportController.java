package com.tomato.live.support;

import com.tomato.live.delivery.DeliveryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/support")
public class SupportController {
    private final DeliveryService delivery;
    public SupportController(DeliveryService delivery){this.delivery=delivery;}
    @PostMapping("/ask") @PreAuthorize("hasAnyRole('CUSTOMER','ADMIN')")
    public Answer ask(@Valid @RequestBody Question q,Authentication auth){var o=delivery.getOrder(q.orderId(),UUID.fromString(auth.getName()),auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN")));String text=switch(o.status()){case "PLACED"->"Your order has been placed and is waiting for the restaurant.";case "ACCEPTED"->"The restaurant accepted your order and is preparing it.";case "READY"->o.riderId()==null?"Your order is ready and dispatch is looking for a rider.":"Your order is ready and a rider has been assigned.";case "PICKED_UP"->"Your order has been picked up and is on the way.";case "DELIVERED"->"Your order has been delivered.";case "CANCELLED"->"Your order was cancelled.";default->"The order status is "+o.status()+".";};return new Answer(text,o.id(),o.status(),o.paymentStatus(),o.riderId());}
    public record Question(@NotNull UUID orderId,@NotBlank String question){}
    public record Answer(String answer,UUID orderId,String orderStatus,String paymentStatus,UUID riderId){}
}

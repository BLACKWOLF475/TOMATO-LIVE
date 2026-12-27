package com.tomato.live.delivery;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;
import java.util.List;
import java.util.UUID;

@RestController
public class DeliveryController {
    private final DeliveryService service;
    public DeliveryController(DeliveryService service) { this.service=service; }

    @PostMapping("/api/restaurants")
    @PreAuthorize("hasAnyRole('RESTAURANT','ADMIN')")
    public Map<String,UUID> restaurant(@Valid @RequestBody RestaurantRequest r, Authentication a) {
        return Map.of("id",service.createRestaurant(id(a),r.name(),r.latitude(),r.longitude()));
    }
    @PostMapping("/api/restaurants/{restaurantId}/menu")
    @PreAuthorize("hasAnyRole('RESTAURANT','ADMIN')")
    public Map<String,UUID> menu(@PathVariable UUID restaurantId,@Valid @RequestBody MenuRequest r,Authentication a) { return Map.of("id",service.addMenuItem(id(a),restaurantId,r.name(),r.price())); }
    @PostMapping("/api/orders")
    @PreAuthorize("hasRole('CUSTOMER')")
    public DeliveryService.OrderView create(@Valid @RequestBody OrderRequest r,@RequestHeader(value="Idempotency-Key",required=false) String key,Authentication a) {
        var items=r.items().stream().map(x->new DeliveryService.ItemQuantity(x.menuItemId(),x.quantity())).toList();
        return service.createOrder(id(a),r.restaurantId(),items,r.deliveryLatitude(),r.deliveryLongitude(),key);
    }
    @GetMapping("/api/orders/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER','RESTAURANT','RIDER','ADMIN')")
    public DeliveryService.OrderView get(@PathVariable UUID id,Authentication a) { return service.getOrder(id,id(a),a.getAuthorities().stream().anyMatch(x->x.getAuthority().equals("ROLE_ADMIN"))); }
    @PatchMapping("/api/orders/{id}/status")
    @PreAuthorize("hasAnyRole('CUSTOMER','RESTAURANT','RIDER','ADMIN')")
    public DeliveryService.OrderView status(@PathVariable UUID id,@RequestBody StatusRequest r,Authentication a) {
        String role=a.getAuthorities().iterator().next().getAuthority().substring(5);
        return service.transition(id(a),role,id,r.status());
    }
    @GetMapping("/api/orders/{id}/history")
    @PreAuthorize("hasAnyRole('CUSTOMER','RESTAURANT','RIDER','ADMIN')")
    public Object history(@PathVariable UUID id,Authentication a) { service.getOrder(id,id(a),a.getAuthorities().stream().anyMatch(x->x.getAuthority().equals("ROLE_ADMIN"))); return service.history(id); }
    @PostMapping("/api/riders/location")
    @PreAuthorize("hasRole('RIDER')")
    public Map<String,UUID> location(@Valid @RequestBody LocationRequest r,Authentication a) { return Map.of("riderId",service.updateLocation(id(a),r.latitude(),r.longitude())); }
    @PatchMapping("/api/riders/availability")
    @PreAuthorize("hasRole('RIDER')")
    public Map<String,Boolean> availability(@RequestBody AvailabilityRequest r,Authentication a) { service.setRiderOnline(id(a),r.online()); return Map.of("online",r.online()); }
    @PostMapping("/api/offers/{offerId}/accept")
    @PreAuthorize("hasRole('RIDER')")
    public DeliveryService.OrderView accept(@PathVariable UUID offerId,Authentication a) { return service.acceptOffer(id(a),offerId); }
    @PostMapping("/api/offers/{offerId}/reject")
    @PreAuthorize("hasRole('RIDER')")
    public DeliveryService.OrderView reject(@PathVariable UUID offerId,Authentication a) { return service.rejectOffer(id(a),offerId); }
    @GetMapping("/api/riders/offers")
    @PreAuthorize("hasRole('RIDER')")
    public Object offers(Authentication a) { return service.offersFor(id(a)); }

    private static UUID id(Authentication a) { return UUID.fromString(a.getName()); }
    public record RestaurantRequest(@NotBlank @Size(max=160) String name,double latitude,double longitude) { }
    public record OrderRequest(@NotNull UUID restaurantId,@NotEmpty List<@Valid ItemRequest> items,
                               @jakarta.validation.constraints.DecimalMin("-90.0") @jakarta.validation.constraints.DecimalMax("90.0") double deliveryLatitude,
                               @jakarta.validation.constraints.DecimalMin("-180.0") @jakarta.validation.constraints.DecimalMax("180.0") double deliveryLongitude) { }
    public record ItemRequest(@NotNull UUID menuItemId,@NotNull @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(50) Integer quantity) { }
    public record MenuRequest(@NotBlank @Size(max=160) String name,@NotNull @DecimalMin("0.01") BigDecimal price) { }
    public record AvailabilityRequest(boolean online) { }
    public record StatusRequest(@NotBlank String status) { }
    public record LocationRequest(double latitude,double longitude) { }
}

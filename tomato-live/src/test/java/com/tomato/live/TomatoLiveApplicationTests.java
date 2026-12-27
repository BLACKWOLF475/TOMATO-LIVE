package com.tomato.live;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class TomatoLiveApplicationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test
    void customerCanRegisterCreatePricedOrderAndReadGroundedStatus() throws Exception {
        String suffix=UUID.randomUUID().toString();
        String restaurantToken=register("restaurant-"+suffix+"@example.test","restaurant-password-123","RESTAURANT");
        var restaurantBody=mvc.perform(post("/api/restaurants").header("Authorization","Bearer "+restaurantToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Test Kitchen\",\"latitude\":12.9,\"longitude\":77.6}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        UUID restaurant=UUID.fromString(json.readTree(restaurantBody).get("id").asString());
        var menuBody=mvc.perform(post("/api/restaurants/"+restaurant+"/menu").header("Authorization","Bearer "+restaurantToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Meal\",\"price\":\"12.50\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        UUID item=UUID.fromString(json.readTree(menuBody).get("id").asString());
        String customerToken=register("customer-"+suffix+"@example.test","customer-password-123","CUSTOMER");
        String payload="{\"restaurantId\":\""+restaurant+"\",\"items\":[{\"menuItemId\":\""+item+"\",\"quantity\":2}],\"deliveryLatitude\":12.91,\"deliveryLongitude\":77.61}";
        String orderBody=mvc.perform(post("/api/orders").header("Authorization","Bearer "+customerToken).header("Idempotency-Key","test-"+suffix)
                .contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(25.00)).andReturn().getResponse().getContentAsString();
        UUID order=UUID.fromString(json.readTree(orderBody).get("id").asString());
        String replay=mvc.perform(post("/api/orders").header("Authorization","Bearer "+customerToken).header("Idempotency-Key","test-"+suffix)
                .contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertEquals(order,UUID.fromString(json.readTree(replay).get("id").asString()));
        mvc.perform(patch("/api/orders/"+order+"/status").header("Authorization","Bearer "+restaurantToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isBadRequest());

        String eventId="evt-"+suffix, timestamp=Long.toString(Instant.now().getEpochSecond());
        String payment="{\"orderId\":\""+order+"\",\"paymentId\":\"pay-"+suffix+"\",\"amount\":\"25.00\",\"currency\":\"INR\",\"status\":\"SUCCEEDED\"}";
        String signature=sign(timestamp+"."+eventId+"."+payment);
        mvc.perform(post("/api/payments/webhook").header("X-Webhook-Event-Id",eventId).header("X-Webhook-Timestamp",timestamp)
                .header("X-Webhook-Signature",signature).contentType(MediaType.APPLICATION_JSON).content(payment))
                .andExpect(status().isOk()).andExpect(jsonPath("$.duplicate").value(false));
        mvc.perform(post("/api/payments/webhook").header("X-Webhook-Event-Id",eventId).header("X-Webhook-Timestamp",timestamp)
                .header("X-Webhook-Signature",signature).contentType(MediaType.APPLICATION_JSON).content(payment))
                .andExpect(status().isOk()).andExpect(jsonPath("$.duplicate").value(true));
        mvc.perform(patch("/api/orders/"+order+"/status").header("Authorization","Bearer "+restaurantToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACCEPTED"));
        String riderToken=register("rider-"+suffix+"@example.test","rider-password-123","RIDER");
        mvc.perform(patch("/api/riders/availability").header("Authorization","Bearer "+riderToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"online\":true}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/riders/location").header("Authorization","Bearer "+riderToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"latitude\":12.901,\"longitude\":77.601}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/orders/"+order+"/status").header("Authorization","Bearer "+restaurantToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"READY\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("READY"));
        String offers=mvc.perform(get("/api/riders/offers").header("Authorization","Bearer "+riderToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        UUID offer=UUID.fromString(json.readTree(offers).get(0).get("offerId").asString());
        mvc.perform(post("/api/offers/"+offer+"/accept").header("Authorization","Bearer "+riderToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.riderId").isNotEmpty());
        mvc.perform(get("/api/orders/"+order+"/track/snapshot").header("Authorization","Bearer "+customerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.riderLocation.latitude").isNumber());
        mvc.perform(patch("/api/orders/"+order+"/status").header("Authorization","Bearer "+riderToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PICKED_UP\"}")).andExpect(status().isOk());
        mvc.perform(patch("/api/orders/"+order+"/status").header("Authorization","Bearer "+riderToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DELIVERED\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/support/ask").header("Authorization","Bearer "+customerToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"orderId\":\""+order+"\",\"question\":\"Where is my order?\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.orderStatus").value("DELIVERED"));
    }

    @Test
    void privateEndpointsRequireJwtAndAdminSelfRegistrationIsBlocked() throws Exception {
        mvc.perform(get("/api/orders/"+UUID.randomUUID())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"admin-self@example.test\",\"password\":\"long-password-123\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void registrationNormalizesEmailAndLoginIssuesUsableJwt() throws Exception {
        String suffix=UUID.randomUUID().toString();
        String email="Mixed-"+suffix+"@Example.Test";
        String body=mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("email",email,"password","customer-password-123","role","CUSTOMER"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email.trim().toLowerCase()))
                .andReturn().getResponse().getContentAsString();
        String login=mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("email",email.trim().toUpperCase(),"password","customer-password-123"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/orders/"+UUID.randomUUID()).header("Authorization","Bearer "+json.readTree(login).get("token").asString()))
                .andExpect(status().isNotFound());
        org.junit.jupiter.api.Assertions.assertFalse(json.readTree(body).get("token").asString().isBlank());
    }

    @Test
    void duplicateEmailRegistrationReturnsConflict() throws Exception {
        String email="duplicate-"+UUID.randomUUID()+"@example.test";
        register(email,"customer-password-123","CUSTOMER");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("email",email.toUpperCase(),"password","customer-password-123","role","CUSTOMER"))))
                .andExpect(status().isConflict());
    }

    @Test
    void customerCannotReadAnotherCustomersOrder() throws Exception {
        String suffix=UUID.randomUUID().toString();
        Fixture fixture=fixture(suffix);
        String otherCustomer=register("other-"+suffix+"@example.test","customer-password-123","CUSTOMER");
        mvc.perform(get("/api/orders/"+fixture.order()).header("Authorization","Bearer "+otherCustomer))
                .andExpect(status().isNotFound());
    }

    @Test
    void restaurantCannotAcceptOrderBeforePaymentSucceeds() throws Exception {
        Fixture fixture=fixture(UUID.randomUUID().toString());
        mvc.perform(patch("/api/orders/"+fixture.order()+"/status").header("Authorization","Bearer "+fixture.restaurantToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("Payment must succeed before restaurant acceptance"));
    }

    @Test
    void invalidWebhookSignatureIsRejected() throws Exception {
        String eventId="bad-signature-"+UUID.randomUUID();
        String timestamp=Long.toString(Instant.now().getEpochSecond());
        String payload="{\"orderId\":\""+UUID.randomUUID()+"\",\"paymentId\":\"pay-invalid\",\"amount\":\"10.00\",\"currency\":\"INR\",\"status\":\"SUCCEEDED\"}";
        mvc.perform(post("/api/payments/webhook").header("X-Webhook-Event-Id",eventId).header("X-Webhook-Timestamp",timestamp)
                        .header("X-Webhook-Signature","00".repeat(32)).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void staleWebhookTimestampIsRejected() throws Exception {
        String eventId="stale-"+UUID.randomUUID();
        String timestamp=Long.toString(Instant.now().minusSeconds(600).getEpochSecond());
        String payload="{}";
        mvc.perform(post("/api/payments/webhook").header("X-Webhook-Event-Id",eventId).header("X-Webhook-Timestamp",timestamp)
                        .header("X-Webhook-Signature",sign(timestamp+"."+eventId+"."+payload))
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error").value("Webhook timestamp outside replay window"));
    }

    @Test
    void restaurantRoleCannotCreateCustomerOrder() throws Exception {
        String restaurant=register("role-restaurant-"+UUID.randomUUID()+"@example.test","restaurant-password-123","RESTAURANT");
        String payload="{\"restaurantId\":\""+UUID.randomUUID()+"\",\"items\":[{\"menuItemId\":\""+UUID.randomUUID()+"\",\"quantity\":1}],\"deliveryLatitude\":12.9,\"deliveryLongitude\":77.6}";
        mvc.perform(post("/api/orders").header("Authorization","Bearer "+restaurant).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isForbidden());
    }

    @Test
    void outOfRangeOrderCoordinatesFailRequestValidation() throws Exception {
        String customer=register("coordinate-"+UUID.randomUUID()+"@example.test","customer-password-123","CUSTOMER");
        String payload="{\"restaurantId\":\""+UUID.randomUUID()+"\",\"items\":[{\"menuItemId\":\""+UUID.randomUUID()+"\",\"quantity\":1}],\"deliveryLatitude\":91.0,\"deliveryLongitude\":77.6}";
        mvc.perform(post("/api/orders").header("Authorization","Bearer "+customer).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("Request validation failed"));
    }

    private Fixture fixture(String suffix) throws Exception {
        String restaurantToken=register("fixture-restaurant-"+suffix+"@example.test","restaurant-password-123","RESTAURANT");
        String restaurantBody=mvc.perform(post("/api/restaurants").header("Authorization","Bearer "+restaurantToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Fixture Kitchen\",\"latitude\":12.9,\"longitude\":77.6}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        UUID restaurant=UUID.fromString(json.readTree(restaurantBody).get("id").asString());
        String menuBody=mvc.perform(post("/api/restaurants/"+restaurant+"/menu").header("Authorization","Bearer "+restaurantToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Fixture Meal\",\"price\":\"10.00\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        UUID menuItem=UUID.fromString(json.readTree(menuBody).get("id").asString());
        String customerToken=register("fixture-customer-"+suffix+"@example.test","customer-password-123","CUSTOMER");
        String payload="{\"restaurantId\":\""+restaurant+"\",\"items\":[{\"menuItemId\":\""+menuItem+"\",\"quantity\":1}],\"deliveryLatitude\":12.91,\"deliveryLongitude\":77.61}";
        String orderBody=mvc.perform(post("/api/orders").header("Authorization","Bearer "+customerToken).header("Idempotency-Key","fixture-"+suffix)
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new Fixture(restaurantToken,customerToken,UUID.fromString(json.readTree(orderBody).get("id").asString()));
    }

    private record Fixture(String restaurantToken,String customerToken,UUID order) { }

    private String register(String email,String password,String role) throws Exception {
        String body=mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\""+email+"\",\"password\":\""+password+"\",\"role\":\""+role+"\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asString();
    }

    private String sign(String value) throws Exception {
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("development-payment-secret-change-this".getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }
}

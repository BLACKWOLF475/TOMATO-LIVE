package com.tomato.live.payment;

import tools.jackson.databind.ObjectMapper;
import com.tomato.live.common.config.UnauthorizedWebhookException;
import com.tomato.live.common.config.ApiNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class PaymentService {
    private final JdbcTemplate db; private final ObjectMapper json; private final byte[] secret;
    public PaymentService(JdbcTemplate db,ObjectMapper json,@Value("${tomato.payment-webhook-secret}") String secret){this.db=db;this.json=json;this.secret=secret.getBytes(StandardCharsets.UTF_8);if(secret.length()<32)throw new IllegalStateException("Payment webhook secret must be at least 32 characters");}
    @Transactional
    public Result webhook(String eventId,String timestamp,String signature,String raw) {
        long seconds; try { seconds=Long.parseLong(timestamp); } catch(Exception e){throw new UnauthorizedWebhookException("Invalid webhook timestamp");}
        if(Math.abs(Instant.now().getEpochSecond()-seconds)>300)throw new UnauthorizedWebhookException("Webhook timestamp outside replay window");
        byte[] expected=hmac(timestamp+"."+eventId+"."+raw); byte[] supplied; try{supplied=HexFormat.of().parseHex(signature);}catch(Exception e){throw new UnauthorizedWebhookException("Invalid webhook signature");}
        if(!MessageDigest.isEqual(expected,supplied))throw new UnauthorizedWebhookException("Invalid webhook signature");
        Event event;try{event=json.readValue(raw,Event.class);}catch(Exception e){throw new IllegalArgumentException("Invalid payment event");}
        if(event.orderId()==null||event.paymentId()==null||event.amount()==null||event.status()==null||!"INR".equals(event.currency()))throw new IllegalArgumentException("Payment event fields are invalid");
        if(db.queryForObject("SELECT count(*) FROM payment_event WHERE event_id=?",Integer.class,eventId)>0)return new Result(eventId,true);
        var orders=db.query("SELECT total_amount,payment_status FROM food_order WHERE id=? FOR UPDATE",(rs,n)->new Object[]{rs.getBigDecimal(1),rs.getString(2)},event.orderId());
        if(orders.isEmpty())throw new ApiNotFoundException("Order not found");
        if(((BigDecimal)orders.getFirst()[0]).compareTo(event.amount())!=0)throw new IllegalArgumentException("Payment amount mismatch");
        if(!event.status().equals("SUCCEEDED")&&!event.status().equals("FAILED"))throw new IllegalArgumentException("Unsupported payment status");
        if("SUCCEEDED".equals(orders.getFirst()[1])) return new Result(eventId,true);
        db.update("INSERT INTO payment_event(event_id,order_id,provider_payment_id,amount,status) VALUES (?,?,?,?,?)",eventId,event.orderId(),event.paymentId(),event.amount(),event.status());
        db.update("UPDATE food_order SET payment_status=?,updated_at=now() WHERE id=?",event.status(),event.orderId());
        return new Result(eventId,false);
    }
    private byte[] hmac(String value){try{Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret,"HmacSHA256"));return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));}catch(Exception e){throw new IllegalStateException(e);}}
    public record Event(UUID orderId,String paymentId,BigDecimal amount,String currency,String status){}
    public record Result(String eventId,boolean duplicate){}
}

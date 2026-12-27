package com.tomato.live.delivery;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

import java.util.UUID;

@Component
public class DeliveryMaintenance {
    private final JdbcTemplate db; private final StringRedisTemplate redis; private final DeliveryService delivery; private final long offlineSeconds;
    public DeliveryMaintenance(JdbcTemplate db,StringRedisTemplate redis,DeliveryService delivery,@Value("${tomato.rider-offline-seconds:60}") long offlineSeconds){this.db=db;this.redis=redis;this.delivery=delivery;this.offlineSeconds=offlineSeconds;}
    @Scheduled(fixedDelay=10_000)
    public void markSilentRidersOffline(){var riders=db.query("SELECT id FROM rider WHERE online=true AND (last_ping_at IS NULL OR last_ping_at<now()-(? * interval '1 second'))",(rs,n)->rs.getObject(1,UUID.class),offlineSeconds);for(UUID id:riders){db.update("UPDATE rider SET online=false WHERE id=?",id);redis.opsForGeo().remove("riders:geo",id.toString());redis.delete("rider:heartbeat:"+id);}}
    @Scheduled(fixedDelay=5_000)
    public void retryExpiredOffers(){var expired=db.query("SELECT DISTINCT d.order_id,o.restaurant_id FROM dispatch_offer d JOIN food_order o ON o.id=d.order_id WHERE d.status='PENDING' AND d.expires_at<=now() AND o.status='READY' AND o.rider_id IS NULL",(rs,n)->new UUID[]{rs.getObject(1,UUID.class),rs.getObject(2,UUID.class)});for(var row:expired){db.update("UPDATE dispatch_offer SET status='EXPIRED' WHERE order_id=? AND status='PENDING' AND expires_at<=now()",row[0]);delivery.offerNearestRider(row[0],row[1]);}}
}

package com.tomato.live.delivery;

import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import com.tomato.live.tracking.TrackingHub;
import com.tomato.live.common.config.ApiNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class DeliveryService {
    private final JdbcTemplate db;
    private final StringRedisTemplate redis;
    private final TrackingHub tracking;
    private final long offerSeconds;
    private final long offlineSeconds;
    public DeliveryService(JdbcTemplate db, StringRedisTemplate redis, TrackingHub tracking,
                           @Value("${tomato.dispatch-offer-seconds:30}") long offerSeconds,
                           @Value("${tomato.rider-offline-seconds:60}") long offlineSeconds) {
        this.db=db; this.redis=redis; this.tracking=tracking; this.offerSeconds=offerSeconds; this.offlineSeconds=offlineSeconds;
    }

    @Transactional
    public UUID createRestaurant(UUID owner, String name, double lat, double lon) {
        UUID id=UUID.randomUUID();
        db.update("INSERT INTO restaurant(id,owner_id,name,latitude,longitude) VALUES (?,?,?,?,?)",id,owner,name,lat,lon);
        return id;
    }

    @Transactional
    public OrderView createOrder(UUID customer, UUID restaurant, List<ItemQuantity> items, double latitude, double longitude, String key) {
        if (key != null) {
            db.query("SELECT pg_advisory_xact_lock(hashtext(?))", rs -> { }, customer+":"+key);
            var old=db.query("SELECT id,customer_id,restaurant_id,status,payment_status,total_amount,rider_id FROM food_order WHERE customer_id=? AND idempotency_key=?", (rs,n)->view(rs), customer,key);
            if (!old.isEmpty()) return old.getFirst();
        }
        if (items.isEmpty()) throw new IllegalArgumentException("At least one menu item is required");
        BigDecimal amount=BigDecimal.ZERO;
        var priced=new java.util.ArrayList<PricedItem>();
        for (ItemQuantity item:items) {
            var matches=db.query("SELECT price FROM menu_item WHERE id=? AND restaurant_id=? AND available=true",(rs,n)->rs.getBigDecimal(1),item.menuItemId(),restaurant);
            if(matches.isEmpty() || item.quantity()<1 || item.quantity()>50) throw new IllegalArgumentException("Menu item is unavailable or quantity is invalid");
            BigDecimal unit=matches.getFirst(); priced.add(new PricedItem(item.menuItemId(),item.quantity(),unit));
            amount=amount.add(unit.multiply(BigDecimal.valueOf(item.quantity())));
        }
        UUID id=UUID.randomUUID();
        db.update("INSERT INTO food_order(id,customer_id,restaurant_id,status,total_amount,delivery_latitude,delivery_longitude,idempotency_key) VALUES (?, ?, ?, 'PLACED', ?, ?, ?, ?)",id,customer,restaurant,amount,latitude,longitude,key);
        for (PricedItem item:priced) db.update("INSERT INTO order_item(order_id,menu_item_id,quantity,unit_price) VALUES (?,?,?,?)",id,item.id(),item.quantity(),item.price());
        db.update("INSERT INTO order_history(order_id,status,changed_by) VALUES (?,'PLACED',?)",id,customer);
        return getOrder(id, customer, true);
    }

    @Transactional
    public UUID addMenuItem(UUID owner, UUID restaurant, String name, BigDecimal price) {
        if(db.query("SELECT id FROM restaurant WHERE id=? AND owner_id=?",(rs,n)->rs.getObject(1),restaurant,owner).isEmpty()) throw new ApiNotFoundException("Restaurant not found");
        UUID id=UUID.randomUUID(); db.update("INSERT INTO menu_item(id,restaurant_id,name,price) VALUES (?,?,?,?)",id,restaurant,name,price); return id;
    }

    @Transactional
    public void setRiderOnline(UUID user, boolean online) {
        int changed=db.update("UPDATE rider SET online=? WHERE user_id=?",online,user);
        if(changed==0) throw new IllegalArgumentException("Rider profile not found");
        if(!online) { UUID rider=db.queryForObject("SELECT id FROM rider WHERE user_id=?",UUID.class,user); redis.opsForGeo().remove("riders:geo",rider.toString()); redis.delete("rider:heartbeat:"+rider); }
    }

    @Transactional
    public OrderView acceptOffer(UUID user, UUID offerId) {
        UUID rider=db.queryForObject("SELECT id FROM rider WHERE user_id=? FOR UPDATE",UUID.class,user);
        var offers=db.query("SELECT order_id FROM dispatch_offer WHERE id=? AND rider_id=? AND status='PENDING' AND expires_at>now() FOR UPDATE",(rs,n)->rs.getObject("order_id",UUID.class),offerId,rider);
        if(offers.isEmpty()) throw new IllegalArgumentException("Offer is not available");
        UUID order=offers.getFirst();
        int capacity=db.update("UPDATE rider SET active_orders=active_orders+1 WHERE id=? AND active_orders<capacity AND online=true",rider);
        if(capacity!=1) throw new IllegalArgumentException("Rider capacity is full or rider is offline");
        db.update("UPDATE dispatch_offer SET status='ACCEPTED' WHERE id=?",offerId);
        db.update("UPDATE food_order SET rider_id=?,updated_at=now() WHERE id=? AND status='READY' AND rider_id IS NULL",rider,order);
        int assigned=db.queryForObject("SELECT count(*) FROM food_order WHERE id=? AND rider_id=?",Integer.class,order,rider);
        if(assigned!=1) throw new IllegalArgumentException("Order has already been assigned");
        tracking.publish(order,"assignment",java.util.Map.of("riderId",rider));
        return getOrder(order,user,false);
    }

    @Transactional
    public OrderView rejectOffer(UUID user, UUID offerId) {
        UUID rider=db.queryForObject("SELECT id FROM rider WHERE user_id=?",UUID.class,user);
        var rows=db.query("SELECT o.id,o.restaurant_id FROM dispatch_offer d JOIN food_order o ON o.id=d.order_id WHERE d.id=? AND d.rider_id=? AND d.status='PENDING'",(rs,n)->new UUID[]{rs.getObject(1,UUID.class),rs.getObject(2,UUID.class)},offerId,rider);
        if(rows.isEmpty()) throw new IllegalArgumentException("Offer not found");
        UUID order=rows.getFirst()[0], restaurant=rows.getFirst()[1];
        db.update("UPDATE dispatch_offer SET status='REJECTED' WHERE id=?",offerId);
        offerNearestRider(order,restaurant);
        return getOrder(order,user,false);
    }

    @Transactional
    public List<java.util.Map<String,Object>> offersFor(UUID user) {
        UUID rider=db.queryForObject("SELECT id FROM rider WHERE user_id=?",UUID.class,user);
        var expired=db.query("SELECT d.order_id,o.restaurant_id FROM dispatch_offer d JOIN food_order o ON o.id=d.order_id WHERE d.rider_id=? AND d.status='PENDING' AND d.expires_at<=now()",(rs,n)->new UUID[]{rs.getObject(1,UUID.class),rs.getObject(2,UUID.class)},rider);
        db.update("UPDATE dispatch_offer SET status='EXPIRED' WHERE rider_id=? AND status='PENDING' AND expires_at<=now()",rider);
        for(var row:expired) offerNearestRider(row[0],row[1]);
        return db.query("SELECT id,order_id,expires_at FROM dispatch_offer WHERE rider_id=? AND status='PENDING' AND expires_at>now() ORDER BY created_at",(rs,n)->java.util.Map.<String,Object>of("offerId",rs.getObject("id",UUID.class),"orderId",rs.getObject("order_id",UUID.class),"expiresAt",rs.getTimestamp("expires_at").toInstant()),rider);
    }

    @Transactional
    public OrderView transition(UUID actor, String role, UUID id, String next) {
        var rows=db.query("SELECT id,customer_id,restaurant_id,status,payment_status,total_amount,rider_id FROM food_order WHERE id=? FOR UPDATE",(rs,n)->view(rs),id);
        if(rows.isEmpty()) throw new ApiNotFoundException("Order not found");
        OrderView o=rows.getFirst();
        boolean isOwner=o.customerId().equals(actor);
        boolean restaurantOwner=!db.query("SELECT id FROM restaurant WHERE id=? AND owner_id=?",(rs,n)->rs.getObject(1),o.restaurantId(),actor).isEmpty();
        String target=next.toUpperCase();
        boolean allowed=switch(o.status()) {
            case "PLACED" -> target.equals("ACCEPTED") && (restaurantOwner||role.equals("ADMIN")) || target.equals("CANCELLED") && (isOwner||restaurantOwner||role.equals("ADMIN"));
            case "ACCEPTED" -> target.equals("READY") && (restaurantOwner||role.equals("ADMIN")) || target.equals("CANCELLED") && (restaurantOwner||role.equals("ADMIN"));
            case "READY" -> target.equals("PICKED_UP") && role.equals("RIDER") || target.equals("CANCELLED") && role.equals("ADMIN");
            case "PICKED_UP" -> target.equals("DELIVERED") && role.equals("RIDER") || target.equals("CANCELLED") && role.equals("ADMIN");
            default -> false;
        };
        if(!allowed) throw new IllegalArgumentException("Invalid order transition");
        if(target.equals("ACCEPTED") && !o.paymentStatus().equals("SUCCEEDED")) throw new IllegalArgumentException("Payment must succeed before restaurant acceptance");
        if(role.equals("RIDER") && (o.riderId()==null || db.query("SELECT id FROM rider WHERE id=? AND user_id=?",(rs,n)->rs.getObject(1),o.riderId(),actor).isEmpty())) throw new IllegalArgumentException("Order is not assigned to this rider");
        db.update("UPDATE food_order SET status=?,updated_at=now() WHERE id=?",target,id);
        db.update("INSERT INTO order_history(order_id,status,changed_by) VALUES (?,?,?)",id,target,actor);
        if(target.equals("READY")) offerNearestRider(id,o.restaurantId());
        if(target.equals("DELIVERED")) db.update("UPDATE rider SET active_orders=GREATEST(active_orders-1,0) WHERE id=?",o.riderId());
        if(target.equals("CANCELLED")) {
            db.update("UPDATE dispatch_offer SET status='EXPIRED' WHERE order_id=? AND status='PENDING'",id);
            if(o.riderId()!=null) db.update("UPDATE rider SET active_orders=GREATEST(active_orders-1,0) WHERE id=?",o.riderId());
        }
        tracking.publish(id,"status",java.util.Map.of("orderId",id,"status",target));
        return getOrder(id,actor,true);
    }

    public OrderView getOrder(UUID id, UUID actor, boolean admin) {
        var rows=db.query("SELECT id,customer_id,restaurant_id,status,payment_status,total_amount,rider_id FROM food_order WHERE id=?",(rs,n)->view(rs),id);
        if(rows.isEmpty()) throw new ApiNotFoundException("Order not found");
        OrderView o=rows.getFirst();
        boolean restaurantOwner=!db.query("SELECT id FROM restaurant WHERE id=? AND owner_id=?",(rs,n)->rs.getObject(1),o.restaurantId(),actor).isEmpty();
        boolean riderOwner=o.riderId()!=null && !db.query("SELECT id FROM rider WHERE id=? AND user_id=?",(rs,n)->rs.getObject(1),o.riderId(),actor).isEmpty();
        if(!admin && !o.customerId().equals(actor) && !restaurantOwner && !riderOwner) throw new ApiNotFoundException("Order not found");
        return o;
    }

    @Transactional
    public UUID updateLocation(UUID user, double lat, double lon) {
        if(lat < -90 || lat > 90 || lon < -180 || lon > 180) throw new IllegalArgumentException("Coordinates are out of range");
        UUID rider=db.queryForObject("SELECT id FROM rider WHERE user_id=?",UUID.class,user);
        db.update("UPDATE rider SET online=true,last_ping_at=now() WHERE id=?",rider);
        redis.opsForGeo().add("riders:geo",new Point(lon,lat),rider.toString());
        redis.opsForValue().set("rider:heartbeat:"+rider,"1",Duration.ofSeconds(60));
        var orders=db.query("SELECT id FROM food_order WHERE rider_id=? AND status IN ('READY','PICKED_UP')",(rs,n)->rs.getObject(1,UUID.class),rider);
        for(UUID order:orders) tracking.publish(order,"location",java.util.Map.of("riderId",rider,"latitude",lat,"longitude",lon,"updatedAt",Instant.now().toString()));
        return rider;
    }

    public Object tracking(UUID id,UUID actor,boolean admin) {
        OrderView order=getOrder(id,actor,admin);
        Object location="unavailable"; int eta=0;
        if(order.riderId()!=null) {
            var positions=redis.opsForGeo().position("riders:geo",order.riderId().toString());
            if(positions!=null&&!positions.isEmpty()&&positions.getFirst()!=null) {
                Point p=positions.getFirst(); location=java.util.Map.of("latitude",p.getY(),"longitude",p.getX());
                var r=db.queryForMap("SELECT r.latitude,r.longitude,o.delivery_latitude,o.delivery_longitude FROM food_order o JOIN restaurant r ON r.id=o.restaurant_id WHERE o.id=?",id);
                double pickup=haversineKm(p.getY(),p.getX(),((Number)r.get("latitude")).doubleValue(),((Number)r.get("longitude")).doubleValue());
                double delivery=haversineKm(((Number)r.get("latitude")).doubleValue(),((Number)r.get("longitude")).doubleValue(),((Number)r.get("delivery_latitude")).doubleValue(),((Number)r.get("delivery_longitude")).doubleValue());
                eta=(int)Math.ceil((pickup+delivery)*1.3/25.0*60.0+3.0);
            }
        }
        return java.util.Map.of("orderId",id,"status",order.status(),"riderLocation",location,"etaMinutes",eta,"updatedAt",Instant.now().toString());
    }

    private static double haversineKm(double lat1,double lon1,double lat2,double lon2){
        double p1=Math.toRadians(lat1),p2=Math.toRadians(lat2),dLat=p2-p1,dLon=Math.toRadians(lon2-lon1);
        double a=Math.sin(dLat/2)*Math.sin(dLat/2)+Math.cos(p1)*Math.cos(p2)*Math.sin(dLon/2)*Math.sin(dLon/2);
        return 6371.0*2.0*Math.atan2(Math.sqrt(a),Math.sqrt(1-a));
    }

    public List<java.util.Map<String,Object>> history(UUID order){return db.query("SELECT status,changed_by,changed_at FROM order_history WHERE order_id=? ORDER BY id",(rs,n)->java.util.Map.<String,Object>of("status",rs.getString("status"),"changedBy",rs.getObject("changed_by",UUID.class),"changedAt",rs.getTimestamp("changed_at").toInstant()),order);}

    @Transactional
    public UUID offerNearestRider(UUID order, UUID restaurant) {
        var location=db.queryForMap("SELECT latitude,longitude FROM restaurant WHERE id=?",restaurant);
        var center=new Point(((Number)location.get("longitude")).doubleValue(),((Number)location.get("latitude")).doubleValue());
        var candidates=redis.opsForGeo().radius("riders:geo",new Circle(center,new Distance(10,Metrics.KILOMETERS)),RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs().includeDistance().sortAscending().limit(50));
        if(candidates==null) return null;
        var previouslyTried=db.query("SELECT rider_id FROM dispatch_offer WHERE order_id=?",(rs,n)->rs.getObject(1,UUID.class),order);
        for(var candidate:candidates) {
            UUID rider=UUID.fromString(candidate.getContent().getName());
            if(previouslyTried.contains(rider)) continue;
            if(Boolean.TRUE.equals(redis.hasKey("rider:heartbeat:"+rider))) {
                var eligible=db.query("SELECT id FROM rider WHERE id=? AND online=true AND active_orders<capacity AND last_ping_at>now()-(? * interval '1 second') FOR UPDATE",(rs,n)->rs.getObject(1),rider,offlineSeconds);
                if(!eligible.isEmpty()) {
                    UUID offer=UUID.randomUUID();
                    db.update("INSERT INTO dispatch_offer(id,order_id,rider_id,status,expires_at) VALUES (?, ?, ?, 'PENDING', now() + (? * interval '1 second'))",offer,order,rider,offerSeconds);
                    return offer;
                }
            }
        }
        return null;
    }

    private static OrderView view(java.sql.ResultSet r) throws java.sql.SQLException {
        return new OrderView(r.getObject("id",UUID.class),r.getObject("customer_id",UUID.class),r.getObject("restaurant_id",UUID.class),r.getString("status"),r.getString("payment_status"),r.getBigDecimal("total_amount"),r.getObject("rider_id",UUID.class));
    }
    public record ItemQuantity(UUID menuItemId,int quantity) { }
    private record PricedItem(UUID id,int quantity,BigDecimal price) { }
    public record OrderView(UUID id,UUID customerId,UUID restaurantId,String status,String paymentStatus,BigDecimal totalAmount,UUID riderId) { }
}

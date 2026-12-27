package com.tomato.live.tracking;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class TrackingHub {
    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<SseEmitter>> streams=new ConcurrentHashMap<>();
    public SseEmitter subscribe(UUID orderId,Object snapshot) {
        SseEmitter emitter=new SseEmitter(300_000L);
        var list=streams.computeIfAbsent(orderId,k->new CopyOnWriteArrayList<>());
        list.add(emitter);
        emitter.onCompletion(()->remove(orderId,emitter)); emitter.onTimeout(()->remove(orderId,emitter)); emitter.onError(e->remove(orderId,emitter));
        send(emitter,"snapshot",snapshot); return emitter;
    }
    public void publish(UUID orderId,String event,Object data) {
        var list=streams.get(orderId); if(list==null)return;
        for(var emitter:list) send(emitter,event,data);
    }
    private void send(SseEmitter emitter,String event,Object data) { try { emitter.send(SseEmitter.event().name(event).data(data)); } catch(IOException|IllegalStateException e) { emitter.complete(); } }
    private void remove(UUID id,SseEmitter e) { var list=streams.get(id); if(list!=null){list.remove(e);if(list.isEmpty())streams.remove(id,list);} }
}

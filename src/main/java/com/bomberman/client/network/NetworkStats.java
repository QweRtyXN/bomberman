package com.bomberman.client.network;

import com.bomberman.shared.model.TransportMode;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Live network telemetry displayed in the client HUD to demonstrate parallel TCP and UDP operation.
 */
public class NetworkStats {
    public final AtomicLong tcpSent = new AtomicLong();
    public final AtomicLong tcpReceived = new AtomicLong();
    public final AtomicLong udpSent = new AtomicLong();
    public final AtomicLong udpReceived = new AtomicLong();
    public final AtomicLong udpDroppedOutOfOrder = new AtomicLong();
    public final AtomicInteger pingMs = new AtomicInteger(0);
    public volatile boolean udpBound = false;
    public volatile TransportMode transportMode = TransportMode.HYBRID_UDP;

    public void reset() {
        tcpSent.set(0);
        tcpReceived.set(0);
        udpSent.set(0);
        udpReceived.set(0);
        udpDroppedOutOfOrder.set(0);
        pingMs.set(0);
        udpBound = false;
    }
}

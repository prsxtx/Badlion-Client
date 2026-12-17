package org.badlion.titans.geometry;

import java.util.function.LongSupplier;

/** Local studio time. World/server animations never depend on this clock. */
public final class AnimationClock {
    private final LongSupplier nanos;
    private long anchor;
    private double base;
    private boolean playing=true;
    public AnimationClock(){this(System::nanoTime);}
    public AnimationClock(LongSupplier nanos){this.nanos=nanos;anchor=nanos.getAsLong();}
    public synchronized double seconds(){return Math.min(86400,base+(playing?Math.max(0,nanos.getAsLong()-anchor)/1e9:0));}
    public synchronized boolean playing(){return playing;}
    public synchronized void pause(){base=seconds();playing=false;}
    public synchronized void resume(){if(!playing){anchor=nanos.getAsLong();playing=true;}}
    public synchronized void seek(double seconds){if(!Double.isFinite(seconds))throw new IllegalArgumentException("Invalid studio time");base=Math.max(0,Math.min(86400,seconds));anchor=nanos.getAsLong();}
    public synchronized void step(double seconds){pause();seek(base+seconds);}
    public synchronized void reset(){seek(0);playing=true;}
}

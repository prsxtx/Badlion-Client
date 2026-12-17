package org.badlion.titans.geometry;
enum Easing {
    SMOOTHSTEP,EASE_OUT_CUBIC;
    float at(float progress){float t=Math.max(0,Math.min(1,progress));return this==SMOOTHSTEP?t*t*(3-2*t):1-(1-t)*(1-t)*(1-t);}
}

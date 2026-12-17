package org.badlion.titans.geometry;
public enum Axis { XP,YP,ZP; public record Rotation(Axis axis,float radians){} public Rotation rotation(float radians){return new Rotation(this,radians);} }

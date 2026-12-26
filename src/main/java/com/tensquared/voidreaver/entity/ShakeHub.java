package com.tensquared.voidreaver.entity;

/** Carries shake requests from the boss (common code) to the camera (client code) without touching client classes. */
public final class ShakeHub {
    private ShakeHub() {}

    public static double x, y, z;
    public static float strength;
    public static int ticks;
    public static long serial;

    public static void request(double px, double py, double pz, float s, int t) {
        x = px;
        y = py;
        z = pz;
        strength = s;
        ticks = t;
        serial++;
    }
}

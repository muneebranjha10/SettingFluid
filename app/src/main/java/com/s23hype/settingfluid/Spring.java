package com.s23hype.settingfluid;

/** Analytic damped oscillator, in seconds and density-independent units. */
final class Spring {
    double x, v;
    void advance(double target, double dt, double frequency, double damping) {
        dt = Math.max(0, Math.min(.05, dt));
        double w = 2 * Math.PI * frequency;
        double z = Math.max(.05, Math.min(.98, damping));
        double wd = w * Math.sqrt(1-z*z);
        double d = x-target, a = z*w;
        double e = Math.exp(-a*dt), c = Math.cos(wd*dt), s = Math.sin(wd*dt);
        double b = (v+a*d)/wd;
        x = target+e*(d*c+b*s);
        v = e*((b*wd-a*d)*c+(-d*wd-a*b)*s);
        if(Math.abs(x-target)<.001 && Math.abs(v)<.005){x=target;v=0;}
    }
    boolean moving(double target){return Math.abs(x-target)>.002 || Math.abs(v)>.02;}
}

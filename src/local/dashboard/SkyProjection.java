package local.dashboard;

import java.time.Instant;

/** Converts equatorial sky coordinates into the local north/east/up frame. */
final class SkyProjection {
    static final double LATITUDE = 15.26954, LONGITUDE = 76.38710;
    private static final double LAT = Math.toRadians(LATITUDE);

    static final class Horizontal {
        final double east, north, up;
        Horizontal(double east, double north, double up) {
            this.east=east; this.north=north; this.up=up;
        }
        double altitude() { return Math.toDegrees(Math.asin(Math.max(-1,Math.min(1,up)))); }
    }

    static final class SkyTime {
        private final double days, sidereal, zeta, z, theta;

        SkyTime(Instant instant) {
            days=instant.toEpochMilli()/86_400_000.0+2440587.5-2451545.0;
            double centuries=days/36525.0;
            sidereal=Math.toRadians(normalize(280.46061837+360.98564736629*days
                +0.000387933*centuries*centuries-centuries*centuries*centuries/38710000+LONGITUDE));
            zeta=arcseconds(2306.2181*centuries+0.30188*centuries*centuries+0.017998*centuries*centuries*centuries);
            z=arcseconds(2306.2181*centuries+1.09468*centuries*centuries+0.018203*centuries*centuries*centuries);
            theta=arcseconds(2004.3109*centuries-0.42665*centuries*centuries-0.041833*centuries*centuries*centuries);
        }

        Horizontal star(double raDegrees, double decDegrees) {
            // Catalog coordinates are J2000. Precess to the observation date.
            double ra=Math.toRadians(raDegrees), dec=Math.toRadians(decDegrees);
            double a=Math.cos(dec)*Math.sin(ra+zeta);
            double b=Math.cos(theta)*Math.cos(dec)*Math.cos(ra+zeta)-Math.sin(theta)*Math.sin(dec);
            double c=Math.sin(theta)*Math.cos(dec)*Math.cos(ra+zeta)+Math.cos(theta)*Math.sin(dec);
            return horizontal(Math.atan2(a,b)+z,Math.asin(Math.max(-1,Math.min(1,c))),sidereal);
        }

        Horizontal sun() {
            double meanLongitude=normalize(280.460+0.9856474*days);
            double anomaly=Math.toRadians(normalize(357.528+0.9856003*days));
            double longitude=Math.toRadians(meanLongitude+1.915*Math.sin(anomaly)+0.020*Math.sin(2*anomaly));
            double obliquity=Math.toRadians(23.439-0.0000004*days);
            double ra=Math.atan2(Math.cos(obliquity)*Math.sin(longitude),Math.cos(longitude));
            double dec=Math.asin(Math.sin(obliquity)*Math.sin(longitude));
            return horizontal(ra,dec,sidereal);
        }

        double sunAltitude() { return sun().altitude(); }

        boolean dark() { return sunAltitude()<=-12; }
    }

    private static Horizontal horizontal(double ra, double dec, double sidereal) {
        double hour=sidereal-ra;
        double east=-Math.cos(dec)*Math.sin(hour);
        double north=Math.sin(dec)*Math.cos(LAT)-Math.cos(dec)*Math.cos(hour)*Math.sin(LAT);
        double up=Math.sin(dec)*Math.sin(LAT)+Math.cos(dec)*Math.cos(hour)*Math.cos(LAT);
        return new Horizontal(east,north,up);
    }

    private static double arcseconds(double value) { return Math.toRadians(value/3600); }
    private static double normalize(double value) { return ((value%360)+360)%360; }
}

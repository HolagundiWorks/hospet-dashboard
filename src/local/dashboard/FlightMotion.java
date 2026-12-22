package local.dashboard;

/** Local north-up projection of a reported ADS-B ground track, in nautical miles. */
final class FlightMotion {
    static final double HOSPET_LAT = 15.26954, HOSPET_LON = 76.38710;
    static final long MAX_AGE_MS = 90_000;
    final double trackDegrees;
    private final double eastNm, northNm, speedKnots;
    private final long observedAt;

    FlightMotion(double latitude, double longitude, double trackDegrees, double speedKnots, long observedAt) {
        this.eastNm = (longitude-HOSPET_LON)*60*Math.cos(Math.toRadians(HOSPET_LAT));
        this.northNm = (latitude-HOSPET_LAT)*60;
        this.trackDegrees = trackDegrees;
        this.speedKnots = speedKnots;
        this.observedAt = observedAt;
    }

    Position positionAt(long elapsedNow) {
        long age = Math.max(0, elapsedNow-observedAt);
        if(age>MAX_AGE_MS) return null;
        double distance = speedKnots*age/3_600_000.0;
        double heading = Math.toRadians(trackDegrees);
        return new Position(eastNm+distance*Math.sin(heading), northNm+distance*Math.cos(heading));
    }

    static final class Position {
        final double eastNm, northNm;
        Position(double eastNm, double northNm) { this.eastNm=eastNm; this.northNm=northNm; }
    }
}

package local.dashboard;

public final class FlightMotionTest {
    private static final long START = 10_000;

    public static void main(String[] args) {
        assertPosition(0, 0, 5);
        assertPosition(90, 5, 0);
        assertPosition(180, 0, -5);
        assertPosition(270, -5, 0);

        FlightMotion eastOfHospet = new FlightMotion(FlightMotion.HOSPET_LAT,
            FlightMotion.HOSPET_LON + 1 / (60 * Math.cos(Math.toRadians(FlightMotion.HOSPET_LAT))), 0, 300, START);
        near(eastOfHospet.positionAt(START).eastNm, 1);
        if(eastOfHospet.positionAt(START + FlightMotion.MAX_AGE_MS + 1) != null) {
            throw new AssertionError("Expired reports must disappear");
        }
        System.out.println("North-up projection, movement and expiry passed.");
    }

    private static void assertPosition(double bearing, double east, double north) {
        FlightMotion motion = new FlightMotion(FlightMotion.HOSPET_LAT, FlightMotion.HOSPET_LON, bearing, 300, START);
        FlightMotion.Position position = motion.positionAt(START + 60_000);
        near(position.eastNm, east);
        near(position.northNm, north);
    }

    private static void near(double actual, double expected) {
        if(Math.abs(actual-expected)>0.00001) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}

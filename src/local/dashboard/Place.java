package local.dashboard;

/** Where the sun, the sky, the weather and the aircraft are worked out for. ARLU is made for Hospet; ARTO sets the chosen city. */
final class Place {
    static volatile String name="Hospet";
    static volatile double latitude=15.26954, longitude=76.38710;

    private Place() { }

    static void set(String city,double north,double east) { name=city; latitude=north; longitude=east; }
}

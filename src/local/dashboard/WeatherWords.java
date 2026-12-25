package local.dashboard;

/** Open-Meteo's codes and figures in words. */
final class WeatherWords {
    private WeatherWords() { }

    static String sky(int code) {
        if(code==0) return "Clear";
        if(code==1) return "Mainly clear";
        if(code==2) return "Partly cloudy";
        if(code==3) return "Overcast";
        if(code==45 || code==48) return "Fog";
        if(code>=51 && code<=57) return "Drizzle";
        if(code>=61 && code<=67) return "Rain";
        if(code>=71 && code<=77) return "Snow";
        if(code>=80 && code<=82) return "Showers";
        if(code==85 || code==86) return "Snow showers";
        if(code>=95) return "Thunderstorm";
        return "Unavailable";
    }

    static String direction(double degrees) { return new String[]{"N","NE","E","SE","S","SW","W","NW"}[(int)Math.round(degrees/45)%8]; }

    /** Where a temperature stands, in °C: 0 cold, 1 pleasant, 2 warm, 3 hot, 4 very hot. */
    static int heat(double degrees) { return degrees<18?0:degrees<30?1:degrees<35?2:degrees<40?3:4; }
    /** The colour of its figure: from blue for the cold to the red of an alert. */
    static int heatColor(double degrees) { return Double.isNaN(degrees)?Md.ON_SURFACE_VARIANT:new int[]{Md.PRIMARY,Md.SUCCESS,Md.WARNING,Md.CAUTION,Md.ERROR}[heat(degrees)]; }
    /** How strong a wind is, in km/h by the Beaufort scale: 0 light, 1 fresh, 2 strong, 3 a gale. */
    static int force(double speed) { return speed<29?0:speed<39?1:speed<62?2:3; }
    static int forceColor(double speed) { return Double.isNaN(speed)?Md.ON_SURFACE_VARIANT:new int[]{Md.SUCCESS,Md.WARNING,Md.CAUTION,Md.ERROR}[force(speed)]; }

    static String air(int aqi) {
        return aqi<=50?"Good":aqi<=100?"Moderate":aqi<=150?"Unhealthy for sensitive groups":aqi<=200?"Unhealthy":aqi<=300?"Very unhealthy":"Hazardous";
    }
}

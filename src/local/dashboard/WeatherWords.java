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

    static String air(int aqi) {
        return aqi<=50?"Good":aqi<=100?"Moderate":aqi<=150?"Unhealthy for sensitive groups":aqi<=200?"Unhealthy":aqi<=300?"Very unhealthy":"Hazardous";
    }
}

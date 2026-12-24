package local.dashboard;

import android.text.Html;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The daily Panchanga that Sri Raghavendra Swamy Matha publishes, as its page has it. */
final class Matha {
    static final String PAGE="https://srsmatha.org/panchanga.php?pdate=", EVENTS="https://srsmatha.org/panchangadays.php";

    private Matha() { }

    static String date(String html) {
        Matcher found = Pattern.compile("(?i)<input[^>]*name=[\"']pdate[\"'][^>]*value=[\"'](\\d{4}-\\d{2}-\\d{2})[\"']").matcher(html);
        return found.find() ? found.group(1) : "";
    }

    static String[] read(String html, String expectedDate) {
        if (expectedDate.isEmpty() || !expectedDate.equals(date(html))) return null;
        Matcher paragraphs = Pattern.compile("(?is)<p(?:\\s[^>]*)?>(.*?)</p>").matcher(html);
        while (paragraphs.find()) {
            String body = paragraphs.group(1);
            if (!body.contains("Tithou") || !body.contains("Nakshatre")) continue;
            String[] lines = body.split("(?i)<br\\s*/?>");
            if (lines.length < 6) continue;
            for (int i = 0; i < lines.length; i++) {
                lines[i] = Html.fromHtml(lines[i], Html.FROM_HTML_MODE_LEGACY).toString().trim();
            }
            return lines;
        }
        return null;
    }

    private static String clean(String value) { return value.trim().replaceAll("[,\\s]+$", ""); }
    private static String reform(String value) {
        return clean(value).replace("Parabhavasamvatsare","Parabhava Samvatsara")
            .replace("HemantaRutu","Hemanta Rutu").replace("MargashiraMase","Margashira Masa")
            .replaceAll("(?i)Shukla\\s*Pakshe?","Shukla Paksha").replaceAll("(?i)Krishna\\s*Pakshe?","Krishna Paksha");
    }

    private static int tithiNumber(String name) {
        switch(name.toLowerCase(Locale.ENGLISH).replaceAll("[^a-z]", "")) {
            case "pratipada": case "prathipada": case "prathama": case "pratama": case "padyami": return 1;
            case "dwitiya": case "dwiteeya": case "dvitiya": case "dwithiya": case "vidiya": return 2;
            case "tritiya": case "trithiya": case "trutiya": case "truteeya": case "tadiya": return 3;
            case "chaturthi": case "chathurthi": case "chavithi": return 4;
            case "panchami": return 5;
            case "shashthi": case "shashti": case "shasti": case "sashti": return 6;
            case "saptami": case "sapthami": return 7;
            case "ashtami": case "astami": return 8;
            case "navami": return 9;
            case "dashami": case "dasami": return 10;
            case "ekadashi": case "ekadasi": return 11;
            case "dwadashi": case "dwadasi": case "dvadashi": return 12;
            case "trayodashi": case "trayodasi": return 13;
            case "chaturdashi": case "chaturdasi": case "chathurdashi": return 14;
            case "purnima": case "poornima": case "pournami": case "pournima": case "hunnime": case "amavasya": case "amavasye": return 15;
            default: return 0;
        }
    }

    /** Tithi, paksha with its number, when the tithi ends, nakshatra, yoga, karana, rutu, masa with ayana, and year. `ends` tells when the tithi of this number, 1 to 30, does. */
    static String[] almanac(String[] panchanga,java.util.function.IntFunction<String> ends) {
            String tithi=clean(panchanga[3].replace(" Shubha Tithou","")), paksha=reform(panchanga[2]);
            int number=tithiNumber(tithi);
            String[] yearAndAyana=panchanga[0].split(",",2);
            String year=reform(yearAndAyana[0]).replaceAll("(?i)\\s*Samvatsar(?:e|a)\\b","");
            String ayana=yearAndAyana.length>1?reform(yearAndAyana[1]):"—";
            String[] season=panchanga[1].split(",",2);
            String masa=season.length>1?reform(season[1]).replaceAll("(?i)\\s*Mas(?:e|a)\\b",""):"—";
            String[] nakshatra=panchanga[4].split(",",2), yogakarana=panchanga[5].split(",",2);
            String nak=clean(nakshatra[nakshatra.length-1].replace(" Nakshatre",""));
            String yoga=clean(yogakarana[0].replace(" Yoge",""));
            String karana=yogakarana.length>1?clean(yogakarana[1].replace(" Karana","")):"—";
            String rutu=clean(season[0].replaceAll("(?i)\\s*Rutu",""));
            int absolute=number+(paksha.toLowerCase(Locale.ENGLISH).contains("krishna")?15:0);
            String ending=number>0?ends.apply(absolute):"";
            return new String[]{tithi,paksha+(number>0?" · "+number:""),ending,nak,yoga,karana,rutu,masa+" Masa · "+ayana,year+" Samvatsara"};
    }

}

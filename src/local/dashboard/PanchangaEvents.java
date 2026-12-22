package local.dashboard;

import android.text.Html;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.TreeMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PanchangaEvents {
    private static final Pattern ROW = Pattern.compile("(?is)<tr\\b[^>]*>(.*?)</tr>");
    private static final Pattern CELL = Pattern.compile("(?is)<td\\b[^>]*>(.*?)</td>");
    private static final DateTimeFormatter NUMERIC = DateTimeFormatter.ofPattern("d-M-uuuu", Locale.ENGLISH);
    private static final DateTimeFormatter LONG = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH);
    private final TreeMap<LocalDate, String> entries = new TreeMap<>();

    PanchangaEvents(String page) {
        Matcher rows = ROW.matcher(page.replaceAll("(?s)<!--.*?-->", ""));
        while (rows.find()) {
            Matcher cells = CELL.matcher(rows.group(1));
            if (!cells.find()) continue;
            String dateText = plain(cells.group(1));
            LocalDate date;
            try {
                String[] parts = dateText.split(",", 2);
                date = parts[0].matches("\\d{1,2}-\\d{1,2}-\\d{4}")
                    ? LocalDate.parse(parts[0], NUMERIC)
                    : LocalDate.parse(parts.length == 2 ? parts[1].trim() : parts[0], LONG);
            } catch (Exception invalidDate) { continue; }
            String name = cells.find() ? plain(cells.group(1)) : "Ekadashi";
            if (!name.isEmpty()) entries.merge(date, name, (first, second) -> first.equals(second) ? first : first + " · " + second);
        }
    }

    private static String plain(String html) {
        return Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString().trim();
    }

    boolean available() { return !entries.isEmpty(); }

    String today(LocalDate day) { return entries.get(day); }

    java.util.List<String> upcoming(LocalDate day,int limit) {
        java.util.List<String> result=new java.util.ArrayList<>();
        for(Map.Entry<LocalDate,String> event:entries.tailMap(day,false).entrySet()) {
            if(result.size()>=limit) break;
            result.add(event.getKey().format(DateTimeFormatter.ofPattern("dd MMM",Locale.ENGLISH))+" · "+event.getValue());
        }
        return result;
    }

    String next(LocalDate day) {
        Map.Entry<LocalDate, String> event = entries.higherEntry(day);
        if (event == null) return "No upcoming entry published";
        return event.getKey().format(DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)) + " · " + event.getValue();
    }
}

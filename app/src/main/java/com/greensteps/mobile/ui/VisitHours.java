package com.greensteps.mobile.ui;

import java.util.*;
import java.util.regex.*;
import java.text.SimpleDateFormat;

final class VisitHours {
    static final TimeZone VN = TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
    private static final String[] DAYS = {"","Chủ Nhật","Thứ Hai","Thứ Ba","Thứ Tư","Thứ Năm","Thứ Sáu","Thứ Bảy"};
    private static final Pattern RANGE = Pattern.compile("([01]?\\d|2[0-3]):([0-5]\\d) *[–—-] *(2[0-4]|[01]?\\d):([0-5]\\d)");
    private VisitHours() {}

    static Calendar date(Calendar start,int offset) {
        Calendar value = (Calendar) start.clone();
        value.add(Calendar.DAY_OF_MONTH,offset);
        return value;
    }

    static String format(Calendar day,String pattern) {
        SimpleDateFormat f = new SimpleDateFormat(pattern,Locale.US);
        f.setTimeZone(VN);
        return f.format(day.getTime());
    }

    static String displayDate(String iso) {
        return iso != null && iso.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") ?
                iso.substring(8) + "/" + iso.substring(5,7) + "/" + iso.substring(0,4) : iso;
    }

    static String label(Calendar day) {
        return DAYS[day.get(Calendar.DAY_OF_WEEK)] + " · " + format(day,"dd/MM");
    }

    static String hours(List<String> lines,Calendar date) {
        if (lines == null) return null;
        String key = ExploreFilters.normalize(DAYS[date.get(Calendar.DAY_OF_WEEK)]);
        for (String line : lines) {
            if (line == null) continue;
            int split = line.indexOf(':');
            if (split > 0 && ExploreFilters.normalize(line.substring(0,split)).equals(key))
                return line.substring(split+1).trim();
        }
        return null;
    }

    enum State { UNKNOWN, INSIDE, OUTSIDE }

    static int minutes(String time) {
        return Integer.parseInt(time.substring(0,2))*60 + Integer.parseInt(time.substring(3));
    }

    static State check(String hours,String time) {
        if (hours == null) return State.UNKNOWN;
        String key = ExploreFilters.normalize(hours);
        if (key.equals("dong cua")) return State.OUTSIDE;
        if (key.equals("mo cua ca ngay") || key.equals("mo cua 24 gio")) return State.INSIDE;
        int t = minutes(time);
        boolean known = true;
        for (String part : hours.split(",")) {
            Matcher m = RANGE.matcher(part.trim());
            if (!m.matches()) { known = false; continue; }
            int from = Integer.parseInt(m.group(1))*60 + Integer.parseInt(m.group(2));
            int to = Integer.parseInt(m.group(3))*60 + Integer.parseInt(m.group(4));
            if (to > 1440 || from == to) { known = false; continue; }
            if (t >= from && (t < to || to < from)) return State.INSIDE;
            if (to < from && t < from) known = false;
        }
        return known ? State.OUTSIDE : State.UNKNOWN;
    }

    static String alternative(PlaceSchedule schedule, PlaceSchedule.Visit visit, String hours) {
        int best = Integer.MAX_VALUE;
        String choice = null;
        for (int t=7*60;t<=21*60;t+=30) {
            int distance = Math.abs(t-minutes(visit.time));
            if (distance >= best) continue;
            boolean busy = false;
            for (var other : schedule.visits) if (other != visit && other.day == visit.day &&
                    Math.abs(minutes(other.time)-t) < (other.selected ? 60 : 1)) { busy=true; break; }
            if (busy) continue;
            String time = String.format(Locale.US,"%02d:%02d",t/60,t%60);
            if (check(hours,time) != State.INSIDE) continue;
            best = distance;
            choice = time;
        }
        return choice;
    }
}

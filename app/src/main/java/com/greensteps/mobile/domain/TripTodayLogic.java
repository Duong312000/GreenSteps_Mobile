package com.greensteps.mobile.domain;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Vietnam-local calendar decisions and private per-stop progress; independent of booking or GPS. */
public final class TripTodayLogic {
    private TripTodayLogic() {}
    public static final int MAX_DAYS = 366;
    private static final long DAY_MS = 86_400_000L;
    private static final TimeZone ZONE = TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
    private static final Locale VI = new Locale("vi", "VN");
    private static final Pattern CLOCK = Pattern.compile("^([0-9]{1,2}):([0-9]{2})$");
    public enum Relative { BEFORE, TODAY, AFTER, UNDATED, INVALID }
    public enum Status { PENDING, ARRIVED, COMPLETED, SKIPPED }
    public record Visit(String id, int day, String time, String name, String address) {}
    public record VisitRow(Visit visit, boolean trackable) {}
    public record Window(int days, int recommendedDay, Relative relation, Long start, Long end) {}
    public record Counts(int total, int completed, int skipped, int arrived, int pending) {
        public int finished() { return completed + skipped; }
    }
    public static final class Entry {
        public Status status = Status.PENDING;
        public long arrivedAt, completedAt, skippedAt, updatedAt;
        public String note = "";
        public Entry() {}
        Entry(Entry source) {
            if (source == null) return;
            status = source.status == null ? Status.PENDING : source.status;
            arrivedAt = source.arrivedAt; completedAt = source.completedAt; skippedAt = source.skippedAt;
            updatedAt = source.updatedAt; note = source.note == null ? "" : source.note;
        }
    }
    public static final class LastChange {
        public String id;
        public Entry previous;
        public Entry after;
    }
    public static final class Progress {
        public Map<String,Entry> entries = new LinkedHashMap<>();
        public LastChange last;
        public long startedAt, finishedAt;
        public Progress() {}
        Progress(Progress source) {
            if (source == null) return;
            if (source.entries != null) for (var e : source.entries.entrySet())
                if (validId(e.getKey()) && e.getValue() != null) entries.put(e.getKey(), new Entry(e.getValue()));
            if (source.last != null) {
                last = new LastChange(); last.id = source.last.id;
                last.previous = source.last.previous == null ? null : new Entry(source.last.previous);
                last.after = source.last.after == null ? null : new Entry(source.last.after);
            }
            startedAt = source.startedAt; finishedAt = source.finishedAt;
        }
    }
    private static boolean validId(String id) { return id != null && !id.isBlank() && id.length() <= 512; }
    public static int minutes(String raw) {
        if (raw == null) return -1;
        Matcher m = CLOCK.matcher(raw.trim());
        if (!m.matches()) return -1;
        int h = Integer.parseInt(m.group(1)), min = Integer.parseInt(m.group(2));
        return h < 24 && min < 60 ? h * 60 + min : -1;
    }
    public static Long date(String raw) {
        if (raw == null) return null;
        String value = raw.trim();
        if (value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T.*")) value = value.substring(0,10);
        String pattern = value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") ? "yyyy-MM-dd" :
                value.matches("[0-9]{2}/[0-9]{2}/[0-9]{4}") ? "dd/MM/yyyy" : null;
        if (pattern == null) return null;
        SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.ROOT); f.setLenient(false); f.setTimeZone(ZONE);
        ParsePosition pos = new ParsePosition(0); Date result = f.parse(value, pos);
        return result != null && pos.getIndex() == value.length() ? result.getTime() : null;
    }
    private static long localMidnight(long millis) {
        Calendar c = Calendar.getInstance(ZONE, Locale.ROOT); c.setTimeInMillis(millis);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
    private static long dayOffset(long start, int days) {
        Calendar c = Calendar.getInstance(ZONE, Locale.ROOT); c.setTimeInMillis(start); c.add(Calendar.DATE, days);
        return c.getTimeInMillis();
    }
    public static Window window(String startDate, String endDate, int declaredDays, List<Visit> visits, long now) {
        int days = Math.max(1, Math.min(MAX_DAYS, declaredDays));
        if (visits != null) for (Visit v : visits) if (v != null && v.day() > 0 && v.day() <= MAX_DAYS) days = Math.max(days, v.day());
        Long start = date(startDate), end = date(endDate);
        if (start == null || end == null) {
            boolean malformed = startDate != null && !startDate.isBlank() && start == null || endDate != null && !endDate.isBlank() && end == null;
            return new Window(days, 1, malformed ? Relative.INVALID : Relative.UNDATED, start, end);
        }
        long span = Math.round((end - start) / (double) DAY_MS) + 1;
        if (span < 1 || span > MAX_DAYS || days > span) return new Window(days, 1, Relative.INVALID, start, end);
        days = (int) span; // preserve explicitly dated empty days, not just days containing stops.
        long midnight = localMidnight(now);
        if (midnight < start) return new Window(days, 1, Relative.BEFORE, start, end);
        if (midnight > end) return new Window(days, days, Relative.AFTER, start, end);
        int current = (int) Math.round((midnight - start) / (double) DAY_MS) + 1;
        return new Window(days, Math.max(1, Math.min(days, current)), Relative.TODAY, start, end);
    }
    public static Long dayDate(Window w, int day) {
        if (w == null || w.relation() == Relative.INVALID || w.start() == null || w.end() == null || day < 1 || day > w.days()) return null;
        return dayOffset(w.start(), day - 1);
    }
    private static String format(long millis, String pattern) {
        SimpleDateFormat f = new SimpleDateFormat(pattern, VI); f.setTimeZone(ZONE); return f.format(new Date(millis));
    }
    public static String dayLabel(Window w, int day) {
        Long date = dayDate(w, day); return "Ngày " + day + (date == null ? "" : " · " + format(date,"dd/MM/yyyy"));
    }
    public static String timestamp(long millis) { return millis <= 0 ? "" : format(millis,"HH:mm dd/MM"); }
    public static boolean overdue(Window w, Visit visit, long now) {
        if (visit == null || w == null || w.relation() != Relative.TODAY || visit.day() != w.recommendedDay()) return false;
        Long day = dayDate(w,visit.day()); int minute = minutes(visit.time());
        return day != null && minute >= 0 && now >= day + minute * 60_000L;
    }
    public static List<VisitRow> rows(List<Visit> all, int day) {
        List<VisitRow> rows = new ArrayList<>(); if (all == null) return rows;
        Map<String,Integer> counts = new HashMap<>();
        for (Visit v : all) if (v != null && validId(v.id())) counts.put(v.id(), counts.getOrDefault(v.id(),0)+1);
        for (Visit v : all) if (v != null && v.day() == day)
            rows.add(new VisitRow(v, validId(v.id()) && counts.get(v.id()) == 1));
        // Stable sorting keeps the source order of simultaneous or as-yet unscheduled activities.
        rows.sort(Comparator.comparingInt(row -> { int m = minutes(row.visit().time()); return m < 0 ? Integer.MAX_VALUE : m;}));
        return rows;
    }
    public static Entry entry(Progress progress, String id) {
        return new Entry(progress == null || progress.entries == null || !validId(id) ? null : progress.entries.get(id));
    }
    public static Counts counts(List<VisitRow> rows, Progress progress) {
        int complete=0, skipped=0, arrived=0, pending=0;
        if(rows!=null) for(VisitRow row : rows) {
            Status s = row.trackable() ? entry(progress,row.visit().id()).status : Status.PENDING;
            switch (s) { case COMPLETED: complete++; break; case SKIPPED: skipped++; break; case ARRIVED: arrived++; break; default: pending++; }
        }
        return new Counts(complete+skipped+arrived+pending, complete, skipped, arrived, pending);
    }
    /** An arrival is an already-started visit; don't replace it with a later pending stop. */
    public static VisitRow next(List<VisitRow> rows, Progress progress) {
        if (rows == null) return null;
        for (VisitRow r : rows) if (r.trackable() && entry(progress,r.visit().id()).status == Status.ARRIVED) return r;
        // Show the actual first pending point even if its ID cannot yet be tracked. It is never quietly omitted.
        for (VisitRow r : rows) if (!r.trackable() || entry(progress,r.visit().id()).status == Status.PENDING) return r;
        return null;
    }
    public static Progress change(Progress source, VisitRow row, Status target, String note, long now) {
        if (row == null || !row.trackable() || !validId(row.visit().id()) || target == null || now <= 0) return null;
        if (source != null && source.finishedAt > 0) return null;
        Progress copy = new Progress(source); String id = row.visit().id(); Entry previous = copy.entries.get(id), next = new Entry(previous);
        Status current = next.status;
        if (current == target) return null;
        // Arrival and completion are intentionally distinct actions; no automatic provider check-in.
        if (target == Status.ARRIVED && current != Status.PENDING || target == Status.COMPLETED && current != Status.ARRIVED ||
                target == Status.SKIPPED && current != Status.PENDING && current != Status.ARRIVED || target == Status.PENDING && current == Status.PENDING) return null;
        next.status = target; next.updatedAt = now;
        if (note != null) next.note = clean(note);
        switch (target) {
            case ARRIVED: next.arrivedAt=now; next.completedAt=0; next.skippedAt=0; break;
            case COMPLETED: next.completedAt=now; next.skippedAt=0; break;
            case SKIPPED: next.skippedAt=now; next.completedAt=0; break;
            case PENDING: next.arrivedAt=0; next.completedAt=0; next.skippedAt=0; break;
        }
        copy.entries.put(id,next);
        LastChange last = new LastChange(); last.id=id; last.previous=previous==null?null:new Entry(previous); last.after=new Entry(next); copy.last=last;
        return copy;
    }
    private static String clean(String note) { String n = note == null ? "" : note.trim(); return n.length() <= 500 ? n : n.substring(0,500); }
    public static Progress note(Progress source, VisitRow row, String message, long now) {
        if (row==null || !row.trackable() || !validId(row.visit().id()) || now<=0) return null;
        Progress copy = new Progress(source); if (copy.finishedAt>0) return null;
        String id=row.visit().id(); Entry previous=copy.entries.get(id), next=new Entry(previous);
        String cleaned=clean(message); if (cleaned.equals(next.note)) return null;
        next.note=cleaned;next.updatedAt=now;copy.entries.put(id,next);
        LastChange last=new LastChange();last.id=id;last.previous=previous==null?null:new Entry(previous);last.after=new Entry(next);copy.last=last;
        return copy;
    }
    private static boolean same(Entry a, Entry b) {
        return a!=null && b!=null && a.status==b.status && a.arrivedAt==b.arrivedAt && a.completedAt==b.completedAt && a.skippedAt==b.skippedAt && a.updatedAt==b.updatedAt && Objects.equals(a.note,b.note);
    }
    /** Durable single-operation undo, not a rewind of the entire shared itinerary. */
    public static Progress undo(Progress source) {
        if (source==null || source.finishedAt>0) return null;
        Progress copy=new Progress(source); LastChange last=copy.last;
        if(last==null || !validId(last.id) || !same(copy.entries.get(last.id),last.after)) return null;
        if(last.previous==null) copy.entries.remove(last.id); else copy.entries.put(last.id,new Entry(last.previous));
        copy.last=null;return copy;
    }
    public static Progress start(Progress source,long now) {
        Progress copy=new Progress(source); if(now<=0 || copy.startedAt>0 || copy.finishedAt>0) return null;
        copy.startedAt=now;return copy;
    }
    public static Progress finish(Progress source,long now) {
        Progress copy=new Progress(source); if(now<=0||copy.finishedAt>0) return null;
        if(copy.startedAt<=0) copy.startedAt=now; copy.finishedAt=now;return copy;
    }
    public static Progress reopen(Progress source) {
        Progress copy=new Progress(source);if(copy.finishedAt<=0)return null;copy.finishedAt=0;return copy;
    }
}
import java.util.*;
import java.util.regex.*;

/** 只验证 SubtitleTimeline 的解析/查表逻辑（不参与打包）。与 Kotlin 版逐行对应。 */
public class TestSubtitleParse {

    static final Pattern TIME_LINE = Pattern.compile(
            "^\\s*((?:\\d{1,2}:)?\\d{1,2}:\\d{1,2}[.,]\\d{1,3})\\s*-->\\s*((?:\\d{1,2}:)?\\d{1,2}:\\d{1,2}[.,]\\d{1,3})");
    static final Pattern ASS_TIME = Pattern.compile("\\d{1,2}:\\d{1,2}:\\d{1,2}[.,]\\d{1,3}");

    static class Entry {
        long start, end; String text;
        Entry(long s, long e, String t) { start = s; end = e; text = t; }
    }

    static Long parseTime(String raw) {
        String[] parts = raw.trim().split(":");
        if (parts.length == 0 || parts.length > 3) return null;
        double seconds = 0, scale = 1;
        for (int i = parts.length - 1; i >= 0; i--) {
            String piece = parts[i].replace(',', '.');
            Double v = parseDouble(piece);
            if (v == null) return null;
            seconds += v * scale;
            scale *= 60;
        }
        return (long) (seconds * 1000);
    }

    static Double parseDouble(String s) {
        try { return Double.parseDouble(s); } catch (Exception e) { return null; }
    }

    static String cleanInline(String raw) {
        return raw.replaceAll("\\{[^{}]*}", "")
                .replaceAll("</?[a-zA-Z][^>]*>", "")
                .replace("&nbsp;", " ").replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">").trim();
    }

    static String cleanAss(String raw) {
        return raw.replaceAll("\\{[^{}]*}", "")
                .replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ").trim();
    }

    static List<Entry> parseBlocks(String text) {
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        List<Entry> out = new ArrayList<>();
        int i = 0;
        while (i < lines.length) {
            Matcher m = TIME_LINE.matcher(lines[i].trim());
            if (!m.find()) { i++; continue; }
            Long start = parseTime(m.group(1)), end = parseTime(m.group(2));
            i++;
            StringBuilder body = new StringBuilder();
            while (i < lines.length) {
                String line = lines[i];
                if (line.trim().isEmpty()) break;
                if (TIME_LINE.matcher(line).find()) break;
                Integer idx = parseInt(line.trim());
                if (idx != null && i + 1 < lines.length && TIME_LINE.matcher(lines[i + 1]).find()) break;
                if (body.length() > 0) body.append('\n');
                body.append(cleanInline(line));
                i++;
            }
            if (start != null && end != null && end >= start && body.length() > 0) {
                out.add(new Entry(start, end, body.toString()));
            }
        }
        out.sort(Comparator.comparingLong(e -> e.start));
        return out;
    }

    static Integer parseInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return null; }
    }

    static List<Entry> parseAss(String text) {
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        List<Entry> out = new ArrayList<>();
        boolean inEvents = false;
        int startCol = 1, endCol = 2, textCol = 9, columns = 10;

        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("[")) {
                inEvents = line.equalsIgnoreCase("[Events]");
                continue;
            }
            if (!inEvents) continue;

            if (line.toLowerCase().startsWith("format") && line.substring(6).trim().startsWith(":")) {
                String[] cols = line.substring(line.indexOf(':') + 1).split(",");
                columns = cols.length;
                for (int i = 0; i < cols.length; i++) {
                    String c = cols[i].trim().toLowerCase();
                    if (c.equals("start")) startCol = i;
                    else if (c.equals("end")) endCol = i;
                    else if (c.equals("text")) textCol = i;
                }
                continue;
            }
            if (!line.toLowerCase().startsWith("dialogue:")) continue;

            String[] fields = splitLimit(line.substring(line.indexOf(':') + 1), ',', Math.max(columns, 1));
            boolean ok = false;
            if (fields.length > Math.max(startCol, Math.max(endCol, textCol))) {
                Long start = parseTime(fields[startCol].trim());
                Long end = parseTime(fields[endCol].trim());
                String body = cleanAss(fields[textCol]);
                if (start != null && end != null && end >= start && !body.isEmpty()) {
                    out.add(new Entry(start, end, body));
                    ok = true;
                }
            }
            if (ok) continue;

            Entry lenient = parseAssLine(line);
            if (lenient != null) out.add(lenient);
        }
        out.sort(Comparator.comparingLong(e -> e.start));
        return out;
    }

    static Entry parseAssLine(String line) {
        Matcher m = ASS_TIME.matcher(line);
        if (!m.find()) return null;
        String a = m.group();
        int secondStart = m.end();
        if (!m.find()) return null;
        String b = m.group();
        int secondEnd = m.end();
        Long start = parseTime(a), end = parseTime(b);
        if (start == null || end == null || end < start) return null;
        String rest = line.substring(secondEnd).replaceAll("^[, ]+", "");
        String[] pieces = splitLimit(rest, ',', 7);
        String body = cleanAss(pieces[pieces.length - 1]);
        if (body.isEmpty()) return null;
        return new Entry(start, end, body);
    }

    /** Java 没有 limit 参数，手写一个（保留剩余分隔符）。 */
    static String[] splitLimit(String s, char sep, int limit) {
        if (limit <= 0) return new String[]{s};
        List<String> out = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < s.length() && out.size() < limit - 1; i++) {
            if (s.charAt(i) == sep) {
                out.add(s.substring(start, i));
                start = i + 1;
            }
        }
        out.add(s.substring(start));
        return out.toArray(new String[0]);
    }

    static List<Entry> parse(String text, String ext) {
        boolean assLike = ext.equals("ass") || ext.equals("ssa")
                || text.toLowerCase().contains("[events]")
                || text.toLowerCase().contains("dialogue:");
        List<Entry> primary = assLike ? parseAss(text) : parseBlocks(text);
        if (!primary.isEmpty()) return primary;
        List<Entry> secondary = assLike ? parseBlocks(text) : parseAss(text);
        return secondary.isEmpty() ? primary : secondary;
    }

    /** 与 SubtitleTimeline.cuesAt 相同的查表。 */
    static List<String> cuesAt(List<Entry> entries, long timeMs) {
        List<String> out = new ArrayList<>();
        for (Entry e : entries) {
            if (e.start > timeMs) break;
            if (timeMs <= e.end) out.add(e.text);
        }
        return out;
    }

    static int fails = 0;

    static void check(String name, boolean cond, String detail) {
        System.out.println((cond ? "  ok   " : "  FAIL ") + name + (cond ? "" : "  << " + detail));
        if (!cond) fails++;
    }

    public static void main(String[] a) {
        // ---------- 1. 标准 ASS（CRLF + Format 列定位 + 正文含逗号 + Comment 行） ----------
        String ass = "[Script Info]\r\nScriptType: v4.00+\r\nPlayResX: 1920\r\n\r\n"
                + "[V4+ Styles]\r\nFormat: Name, Fontname, Fontsize, PrimaryColour\r\n"
                + "Style: Default,微软雅黑,60,&H00FFFFFF\r\n\r\n"
                + "[Events]\r\n"
                + "Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\r\n"
                + "Comment: 0,0:00:00.00,0:00:01.00,Default,,0,0,0,,这句不该出现\r\n"
                + "Dialogue: 0,0:00:01.00,0:00:03.50,Default,,0,0,0,,{\\fad(200,200)}第一句，带逗号\r\n"
                + "Dialogue: 1,0:00:04.00,0:00:06.00,Default,,0,0,0,,{\\an8}第二句\\N换行\r\n";
        List<Entry> e1 = parse(ass, "ass");
        check("标准 ASS 条数=2", e1.size() == 2, "size=" + e1.size());
        check("标准 ASS 首条起点=1000ms", !e1.isEmpty() && e1.get(0).start == 1000,
                "" + (e1.isEmpty() ? -1 : e1.get(0).start));
        check("标准 ASS 首条正文", !e1.isEmpty() && e1.get(0).text.equals("第一句，带逗号"),
                e1.isEmpty() ? "" : e1.get(0).text);
        check("标准 ASS 换行转义", e1.size() > 1 && e1.get(1).text.contains("\n"),
                e1.size() > 1 ? e1.get(1).text : "");

        // ---------- 2. 没有 Format 行的 ASS（默认列序） ----------
        String noFormat = "[Events]\n"
                + "Dialogue: 0,0:00:02.00,0:00:04.00,Default,,0,0,0,,无 Format 行\n";
        List<Entry> e2 = parse(noFormat, "ass");
        check("缺 Format 仍能解析", e2.size() == 1 && e2.get(0).start == 2000, "size=" + e2.size());

        // ---------- 3. `Format :` 带空格的写法 ----------
        String spaced = "[Events]\n"
                + "Format : Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n"
                + "Dialogue: 0,0:00:05.00,0:00:07.00,Default,,0,0,0,,空格写法\n";
        List<Entry> e3 = parse(spaced, "ass");
        check("Format 前带空格", e3.size() == 1 && e3.get(0).start == 5000, "size=" + e3.size());

        // ---------- 4. 扩展名骗人：.ass 里装 SRT ----------
        String srtInAss = "1\n00:00:01,000 --> 00:00:02,500\n其实是 SRT\n";
        List<Entry> e4 = parse(srtInAss, "ass");
        check(".ass 里装 SRT 也能解析", e4.size() == 1 && e4.get(0).end == 2500, "size=" + e4.size());

        // ---------- 5. 正文自带时间戳字样，不能被重复计入 ----------
        String weird = "[Events]\n"
                + "Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n"
                + "Dialogue: 0,0:00:08.00,0:00:09.00,Default,,0,0,0,,正文里写了 0:00:10.00 这种时间\n";
        List<Entry> e5 = parse(weird, "ass");
        check("正文含时间戳不重复", e5.size() == 1, "size=" + e5.size());

        // ---------- 6. 时差方向：+0.1 必须让字幕提前 ----------
        List<Entry> line = new ArrayList<>();
        line.add(new Entry(10_000, 12_000, "边界"));
        check("无偏移 9.95s 不显示", cuesAt(line, 9_950).isEmpty(), "");
        check("无偏移 10.00s 显示", cuesAt(line, 10_000).size() == 1, "");
        check("+0.1s：9.95s 就显示（提前）", cuesAt(line, 9_950 + 100).size() == 1, "");
        check("-0.1s：9.95s 仍不显示（延后）", cuesAt(line, 9_950 - 100).isEmpty(), "");
        check("-0.1s：10.05s 仍不显示", cuesAt(line, 10_050 - 100).isEmpty(), "");
        check("-0.1s：10.10s 才显示", cuesAt(line, 10_100 - 100).size() == 1, "");
        check("+0.1s：12.05s 已消失", cuesAt(line, 12_050 + 100).isEmpty(), "");

        // ---------- 7. 空文件 / 只有样式 ----------
        check("空内容返回 0 条", parse("", "ass").isEmpty(), "");
        check("只有样式段返回 0 条", parse("[V4+ Styles]\nFormat: Name\nStyle: A\n", "ass").isEmpty(), "");

        System.out.println(fails == 0 ? "ALL PASS" : (fails + " FAILED"));
    }
}

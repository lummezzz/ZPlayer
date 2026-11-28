import java.util.*;
import java.util.regex.*;

/** 仅用于验证 EpisodeIndex 里的正则/归一化逻辑，不参与打包。 */
public class TestEpisodes {

    static final Pattern SXXEXX = Pattern.compile("(?i)(?:^|[^a-z0-9])S(\\d{1,2})[\\s._-]*E(?:P)?(\\d{1,4})(?![0-9])");
    static final Pattern ZH_EP = Pattern.compile("第\\s*([0-9]{1,4}|[零〇一二三四五六七八九十百两]{1,4})\\s*[集话話回期]");
    static final Pattern EN_EP = Pattern.compile("(?i)(?:^|[^a-z0-9])E(?:P|PISODE)?[\\s._-]*(\\d{1,4})(?![0-9])");
    static final Pattern DASH_EP = Pattern.compile("[\\s._]-[\\s._]*(\\d{1,3})(?![0-9])");
    static final Pattern BRACKET_EP = Pattern.compile("[\\[\\(【]\\s*(\\d{1,4})\\s*[\\]\\)】]");
    static final Pattern TRAIL_EP = Pattern.compile("[\\s._-]+(\\d{1,4})\\s*$");

    static final Set<String> NOISE = new HashSet<>(Arrays.asList(
            "2160p","1440p","1080p","1080i","720p","576p","480p","4k","8k","uhd",
            "hdr","hdr10","dv","dolby","vision","sdr",
            "bluray","bdrip","brrip","webrip","webdl","hdtv","dvdrip","remux","hdrip",
            "dl","bd","rip","dvd","hd","sd",
            "x264","x265","h264","h265","hevc","avc","av1","10bit","8bit",
            "aac","ac3","eac3","ddp","dd","dts","truehd","atmos","flac",
            "chs","cht","gb","big5","eng","jpn","chi","kor","jpnchs",
            "mkv","mp4","m4v","avi","ts","m2ts","mov",
            "fullhd","hdtvrip","web"));

    static String[] analyze(String title) {
        // 返回 {key, label, number}
        String label = null;
        int number = -1;
        String base = title;
        Matcher m = SXXEXX.matcher(title);
        if (m.find()) {
            int s = m.group(1).isEmpty() ? 0 : Integer.parseInt(m.group(1));
            int e = Integer.parseInt(m.group(2));
            label = String.format(Locale.US, "S%02dE%02d", s, e);
            number = s * 1000 + e;
            base = title.substring(0, m.start()) + title.substring(m.end());
        } else if ((m = ZH_EP.matcher(title)).find()) {
            int n = zh(m.group(1));
            label = "第" + n + "集";
            number = n;
            base = title.substring(0, m.start()) + title.substring(m.end());
        } else if ((m = EN_EP.matcher(title)).find()) {
            int n = Integer.parseInt(m.group(1));
            label = "第" + n + "集";
            number = n;
            base = title.substring(0, m.start()) + title.substring(m.end());
        } else if ((m = DASH_EP.matcher(title)).find()) {
            int n = Integer.parseInt(m.group(1));
            label = "第" + n + "集";
            number = n;
            base = title.substring(0, m.start()) + title.substring(m.end());
        } else if ((m = BRACKET_EP.matcher(title)).find()) {
            int n = Integer.parseInt(m.group(1));
            label = "第" + n + "集";
            number = n;
            base = title.substring(0, m.start()) + title.substring(m.end());
        } else if ((m = TRAIL_EP.matcher(title)).find()) {
            int n = Integer.parseInt(m.group(1));
            label = "第" + n + "集";
            number = n;
            base = title.substring(0, m.start()) + title.substring(m.end());
        }
        return new String[]{normalize(base), label, String.valueOf(number)};
    }

    static String normalize(String t) {
        String s = t.toLowerCase(Locale.US)
                .replaceAll("[\\[\\(（【{].*?[\\]\\)）】}]", " ")
                .replaceAll("\\d\\.\\d", " ")
                .replaceAll("[^\\p{L}\\p{N}]+", " ");
        StringBuilder sb = new StringBuilder();
        for (String tok : s.split(" ")) {
            if (tok.isEmpty() || NOISE.contains(tok)) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(tok);
        }
        return sb.toString();
    }

    static int zh(String raw) {
        Map<Character, Integer> d = new HashMap<>();
        d.put('零', 0); d.put('〇', 0); d.put('一', 1); d.put('二', 2); d.put('两', 2); d.put('三', 3);
        d.put('四', 4); d.put('五', 5); d.put('六', 6); d.put('七', 7); d.put('八', 8); d.put('九', 9);
        int v = 0;
        for (char c : raw.toCharArray()) {
            if (c == '十') v = v == 0 ? 10 : v * 10;
            else if (c == '百') v = v == 0 ? 100 : v * 100;
            else if (d.containsKey(c)) v += d.get(c);
        }
        return v;
    }

    public static void main(String[] args) {
        String[] files = {
                "Mushoku Tensei S01E01 1080p WEB-DL x265",
                "Mushoku Tensei S01E02 1080p WEB-DL x265",
                "Mushoku Tensei S01E03 BluRay 2160p HDR",
                "[Lilith-Raws] Sousou no Frieren - 03 [Baha][WEB-DL][1080p][AVC AAC][CHT][MP4]",
                "[Lilith-Raws] Sousou no Frieren - 04 [Baha][WEB-DL][1080p][AVC AAC][CHT][MP4]",
                "三体 第二季 第03集",
                "三体 第二季 第04集",
                "The Last of Us E05 2160p",
                "1917 2019 1080p",
                "movie 2",
        };
        for (String f : files) {
            String[] r = analyze(f);
            System.out.printf("%-70s | key=%-32s label=%-8s n=%s%n", f, "[" + r[0] + "]", r[1], r[2]);
        }
    }
}

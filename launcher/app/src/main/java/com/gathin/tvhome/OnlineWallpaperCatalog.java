package com.gathin.tvhome;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Online catalog of live video scenes (Apple TV Aerials + curated HD scenes) with category filters
 * and local custom file discovery.
 */
final class OnlineWallpaperCatalog {

    static final String CAT_ALL = "all";
    static final String CAT_VIDEO = "video";
    static final String CAT_ANIME = "anime";
    static final String CAT_NATURE = "nature";
    static final String CAT_WATER = "water";
    static final String CAT_CITY = "city";
    static final String CAT_SPACE = "space";
    static final String CAT_CUSTOM = "custom";

    static final class Item {
        final String id;
        final String title;
        final String category;
        final String source;
        final boolean isVideo;
        final String url;
        final String previewUrl;
        final File localFile;
        final String fileName;
        WallpaperAudio audio = WallpaperAudio.UNKNOWN;
        WallpaperAudio verifiedAudio = WallpaperAudio.UNKNOWN;
        String credit = "";

        Item(String id, String title, String category, String source, boolean isVideo, String url, File localFile, String fileName) {
            this(id, title, category, source, isVideo, url, isVideo ? githubPreview(url) : url, localFile, fileName);
        }

        Item(String id, String title, String category, String source, boolean isVideo, String url, String previewUrl, File localFile, String fileName) {
            this.id = id;
            this.title = title;
            this.category = category;
            this.source = source;
            this.isVideo = isVideo;
            this.url = url;
            this.previewUrl = previewUrl;
            this.localFile = localFile;
            this.fileName = fileName;
        }

        private static String githubPreview(String url) {
            if (url == null || !url.contains("adiambassador/wallpapers/main/")) return "";
            String tail = url.substring(url.indexOf("adiambassador/wallpapers/main/") + "adiambassador/wallpapers/main/".length());
            int dot = tail.lastIndexOf('.');
            if (dot > 0) tail = tail.substring(0, dot) + ".jpg";
            return "https://raw.githubusercontent.com/adiambassador/wallpapers/main/.previews/" + tail;
        }
    }

    interface CatalogListener {
        void onLoaded(List<Item> items);
    }

    interface DownloadProgress {
        void onProgress(int percent);
        void onDone(boolean ok, File file);
    }

    private static Item licensedVideo(String id, String title, String category, String source,
                                      String url, String preview, String fileName, WallpaperAudio audio, String credit) {
        Item item = new Item(id, title, category, source, true, url, preview, null, fileName);
        item.audio = audio;
        item.verifiedAudio = audio;
        item.credit = credit;
        return item;
    }

    static List<Item> curatedDefaults(Context ctx) {
        List<Item> list = new ArrayList<>();
        // Original licensed files, directly from Wikimedia. No proxy or new service.
        list.add(licensedVideo("commons_fire", "Fire burning", CAT_NATURE, "Wikimedia Commons · 1080p",
                "https://upload.wikimedia.org/wikipedia/commons/7/74/Fire_burning.webm", "https://thumb.wikimedia.org/wikipedia/commons/thumb/7/74/Fire_burning.webm/500px-Fire_burning.webm.jpg", "commons_fire.webm",
                WallpaperAudio.PRESENT, "Gpkp · CC BY-SA 4.0 · https://creativecommons.org/licenses/by-sa/4.0/"));
        list.add(licensedVideo("commons_sea", "Waves of the sea", CAT_WATER, "Wikimedia Commons · 1080p",
                "https://upload.wikimedia.org/wikipedia/commons/d/d6/Waves_of_the_sea_%28Video%29.webm", "https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d6/Waves_of_the_sea_%28Video%29.webm/500px-Waves_of_the_sea_%28Video%29.webm.jpg", "commons_sea.webm",
                WallpaperAudio.PRESENT, "Amada44 · CC BY-SA 4.0 · https://creativecommons.org/licenses/by-sa/4.0/"));
        list.add(licensedVideo("commons_shore", "Waves on the shore", CAT_WATER, "Wikimedia Commons",
                "https://upload.wikimedia.org/wikipedia/commons/c/c7/Overhead_view_of_waves_on_the_shore.webm", "https://thumb.wikimedia.org/wikipedia/commons/thumb/c/c7/Overhead_view_of_waves_on_the_shore.webm/500px-Overhead_view_of_waves_on_the_shore.webm.jpg", "commons_shore.webm",
                WallpaperAudio.ABSENT, "MGA Photography · CC BY 3.0 · https://creativecommons.org/licenses/by/3.0/"));

        list.add(licensedVideo("commons_kasauli", "Kasauli Hills time lapse", CAT_NATURE, "Wikimedia Commons · 1080p",
                "https://upload.wikimedia.org/wikipedia/commons/f/fd/TIME_LAPSE_KASAULI.webm", "https://thumb.wikimedia.org/wikipedia/commons/thumb/f/fd/TIME_LAPSE_KASAULI.webm/500px-TIME_LAPSE_KASAULI.webm.jpg", "commons_kasauli.webm",
                WallpaperAudio.ABSENT, "Niyati Sharma 1505 · CC BY-SA 4.0 · https://creativecommons.org/licenses/by-sa/4.0/"));

        list.add(licensedVideo("nasa_earth_5570", "Earth with clouds and night lights", CAT_SPACE, "NASA SVS · 1080p60",
                "https://svs.gsfc.nasa.gov/vis/a000000/a005500/a005570/Earth_wAtmos_spin_02_1080p60.mp4",
                "https://svs.gsfc.nasa.gov/vis/a000000/a005500/a005570/Earth_wAtmos_spin_02.01000.preview.jpg",
                "nasa_earth_5570.mp4", WallpaperAudio.ABSENT, "Kel Elkins · NASA SVS · https://svs.gsfc.nasa.gov/5570/"));

        // Built-in Anime live 1080p MP4 scenes (instant, no API wait)
        list.add(new Item("an_gojo_neon", "Gojo Neon Nights · JJK", CAT_ANIME, "Anime Live · 1080p", true,
                "https://raw.githubusercontent.com/adiambassador/wallpapers/main/jjk/gojo-neon-nights.1920x1080.mp4", null, "anime_gojo_neon.mp4"));
        list.add(new Item("an_gojo_blue", "Gojo Blue Eyes · JJK", CAT_ANIME, "Anime Live · 1080p", true,
                "https://raw.githubusercontent.com/adiambassador/wallpapers/main/jjk/gojo-blue-eyes-jjk.1920x1080.mp4", null, "anime_gojo_blue.mp4"));
        list.add(new Item("an_yae_miko", "Yae Miko Moonlit · Genshin", CAT_ANIME, "Anime Live · 1080p", true,
                "https://raw.githubusercontent.com/adiambassador/wallpapers/main/genshin/yae-mikos-moonlit.1920x1080.mp4", null, "anime_yae_moonlit.mp4"));
        list.add(new Item("an_yae_amb", "Yae Miko Ambiance · Genshin", CAT_ANIME, "Anime Live · 1080p", true,
                "https://raw.githubusercontent.com/adiambassador/wallpapers/main/genshin/yae-mikos-enchanted-ambiance.1920x1080.mp4", null, "anime_yae_amb.mp4"));
        list.add(new Item("an_firefly", "Firefly · Honkai Star Rail", CAT_ANIME, "Anime Live · 1080p", true,
                "https://raw.githubusercontent.com/adiambassador/wallpapers/main/honkai/firefly-honkai-star-rail.1920x1080.mp4", null, "anime_firefly.mp4"));
        list.add(new Item("an_evernight", "Evernight · Honkai Star Rail", CAT_ANIME, "Anime Live · 1080p", true,
                "https://raw.githubusercontent.com/adiambassador/wallpapers/main/honkai/evernight-honkai-star-rail.1920x1080.mp4", null, "anime_evernight.mp4"));
        list.add(new Item("an_cyrene", "Cyrene Wings · Honkai", CAT_ANIME, "Anime Live · 1080p", true,
                "https://raw.githubusercontent.com/adiambassador/wallpapers/main/honkai/cyrene-wings-of-bloom.1920x1080.mp4", null, "anime_cyrene.mp4"));

        // Built-in Apple TV Aerials live 1080p SDR video scenes
        list.add(new Item("vid_la_1", "Лос-Анджелес · Побережье", CAT_CITY, "Apple Aerial · 1080p", true,
                "https://sylvan.apple.com/Aerials/2x/Videos/LA_A006_C008_2K_SDR_HEVC.mov", null, "aerial_la_1.mov"));
        list.add(new Item("vid_liwa", "Пустыня Лива · Дюны", CAT_NATURE, "Apple Aerial · 1080p", true,
                "https://sylvan.apple.com/Aerials/2x/Videos/LW_L001_C006_2K_SDR_HEVC.mov", null, "aerial_liwa.mov"));
        list.add(new Item("vid_dubai_1", "Дубай · Небоскрёбы", CAT_CITY, "Apple Aerial · 1080p", true,
                "https://sylvan.apple.com/Aerials/2x/Videos/DB_D008_C010_2K_SDR_HEVC.mov", null, "aerial_dubai_1.mov"));
        list.add(new Item("vid_hk_1", "Гонконг · Бухта", CAT_CITY, "Apple Aerial · 1080p", true,
                "https://sylvan.apple.com/Aerials/2x/Videos/HK_B005_C011_2K_SDR_HEVC.mov", null, "aerial_hk_1.mov"));
        list.add(new Item("vid_greenland", "Гренландия · Ледники", CAT_WATER, "Apple Aerial · 1080p", true,
                "https://sylvan.apple.com/Aerials/2x/Videos/GL_G004_C010_2K_SDR_HEVC.mov", null, "aerial_greenland.mov"));
        list.add(new Item("vid_la_night", "Лос-Анджелес · Ночь", CAT_CITY, "Apple Aerial · 1080p", true,
                "https://sylvan.apple.com/Aerials/2x/Videos/LA_A009_C009_2K_SDR_HEVC.mov", null, "aerial_la_night.mov"));
        list.add(new Item("vid_dubai_2", "Дубай · Закат", CAT_CITY, "Apple Aerial · 1080p", true,
                "https://sylvan.apple.com/Aerials/2x/Videos/DB_D001_C001_2K_SDR_HEVC.mov", null, "aerial_dubai_2.mov"));

        // Local custom files (videos & photos placed by user)
        for (File f : WallpaperPacks.listLocalCustomMedia(ctx)) {
            boolean vid = WallpaperPacks.isVideoFile(f);
            list.add(new Item("local_" + f.getName(), f.getName(), CAT_CUSTOM, "Свой файл", vid,
                    "", f, f.getName()));
        }
        return list;
    }

    static void fetchCatalogAsync(Context ctx, boolean include18Plus, CatalogListener listener) {
        Context app = ctx.getApplicationContext();
        new Thread(() -> {
            Map<String, Item> merged = new LinkedHashMap<>();
            // 1. Curated defaults first so nicely named scenes appear at top
            for (Item item : curatedDefaults(app)) {
                merged.put(item.id, item);
            }

            // 2. Fetch full Apple tvOS, Fire TV & Aerial Community live video feeds
            fetchAerialFeed("https://raw.githubusercontent.com/theothernt/AerialViews/master/app/src/main/res/raw/tvos26.json", "Apple TV · 1080p", merged);
            fetchAerialFeed("https://raw.githubusercontent.com/theothernt/AerialViews/master/app/src/main/res/raw/fireos8.json", "Fire TV · 1080p", merged);
            fetchAerialFeed("https://raw.githubusercontent.com/theothernt/AerialViews/master/app/src/main/res/raw/comm1.json", "Aerial Community", merged);
            fetchAerialFeed("https://raw.githubusercontent.com/theothernt/AerialViews/master/app/src/main/res/raw/comm2.json", "Aerial Community", merged);

            // 3. Fetch full live anime/abstract repository tree from GitHub
            fetchGithubTree("adiambassador/wallpapers", "", include18Plus, merged);
            fetchGithubTree("usman-369/wallpapers", "animated/", include18Plus, merged);

            // Preserve legacy catalog IDs/file names so old downloads remain addressable.
            List<Item> result = new ArrayList<>(merged.values());
            listener.onLoaded(result);
        }, "online-catalog").start();
    }

    private static void fetchAerialFeed(String jsonUrl, String sourceLabel, Map<String, Item> out) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(jsonUrl).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            if (conn.getResponseCode() != 200) return;
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            JSONObject root = new JSONObject(sb.toString());
            JSONArray assets = root.optJSONArray("assets");
            if (assets == null) return;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                String url = a.optString("url-1080-H264", "");
                if (url.isEmpty()) url = a.optString("url-1080-SDR", "");
                if (url.isEmpty()) continue;
                String title = a.optString("title", "").trim();
                String label = title.isEmpty() ? a.optString("accessibilityLabel", "Live Scene") : title;
                if (label.isEmpty()) label = "Live Scene #" + (i + 1);
                String scene = a.optString("scene", "");
                String cat = sceneToCategory(scene + " " + label);
                String preview = a.optString("previewImage-900x580", "");
                String id = a.optString("id", sourceLabel + "_" + i);
                String ext = url.endsWith(".mp4") ? ".mp4" : ".mov";
                String safeName = "vid_" + label.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_") + "_" + Math.abs(id.hashCode() % 10000) + ext;
                out.put("feed_" + id, new Item("feed_" + id, label, cat, sourceLabel, true, url, preview, null, safeName));
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void fetchGithubTree(String repo, String prefix, boolean include18Plus, Map<String, Item> out) {
        HttpURLConnection gh = null;
        try {
            gh = (HttpURLConnection) new URL("https://api.github.com/repos/" + repo + "/git/trees/main?recursive=1").openConnection();
            gh.setConnectTimeout(6000);
            gh.setReadTimeout(7000);
            gh.setRequestProperty("Accept", "application/vnd.github+json");
            if (gh.getResponseCode() != 200) return;
            BufferedReader br = new BufferedReader(new InputStreamReader(gh.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            JSONArray tree = new JSONObject(sb.toString()).optJSONArray("tree");
            if (tree == null) return;
            for (int i = 0; i < tree.length(); i++) {
                JSONObject node = tree.getJSONObject(i);
                String path = node.optString("path", "");
                if (!prefix.isEmpty() && !path.startsWith(prefix)) continue;
                if (path.startsWith(".") || (!path.endsWith(".mp4") && !path.endsWith(".webm"))) continue;
                if (!include18Plus && path.startsWith("goddess_of_victory/")) continue;
                String lower = path.toLowerCase(Locale.ROOT);
                String cat = (lower.contains("abstract") || lower.contains("scenery")) ? CAT_NATURE
                        : (lower.contains("cars") ? CAT_CITY : CAT_ANIME);
                String rawUrl = "https://raw.githubusercontent.com/" + repo + "/main/" + path.replace(" ", "%20");
                String cleanName = prettifyRepoTitle(path);
                String safeFile = "gh_" + repo.replace("/", "_") + "_" + path.replace("/", "_");
                String src = lower.contains("goddess_of_victory/") ? "Anime Live · 18+"
                        : (lower.contains("cars/") ? "Cars Live · 1080p"
                        : (lower.contains("abstract/") ? "Abstract Live" : "Anime Live · GitHub"));
                out.put("gh_" + repo + "_" + path, new Item("gh_" + repo + "_" + path, cleanName, cat, src, true, rawUrl, null, safeFile));
            }
        } catch (Throwable ignored) {
        } finally {
            if (gh != null) gh.disconnect();
        }
    }

    private static String sceneToCategory(String s) {
        String l = s.toLowerCase(Locale.ROOT);
        if (l.contains("city") || l.contains("london") || l.contains("dubai") || l.contains("york") || l.contains("tokyo") || l.contains("miami") || l.contains("hong kong")) return CAT_CITY;
        if (l.contains("sea") || l.contains("ocean") || l.contains("water") || l.contains("lake") || l.contains("beach")) return CAT_WATER;
        if (l.contains("space") || l.contains("earth") || l.contains("moon") || l.contains("aurora")) return CAT_SPACE;
        return CAT_NATURE;
    }

    static void searchOnlineAsync(Context ctx, String query, boolean include18Plus, CatalogListener listener) {
        // Live-video only catalog: online static photo APIs are intentionally excluded.
        listener.onLoaded(Collections.emptyList());
    }

    private static void fetchWallhaven(String query, boolean include18Plus, Map<String, Item> out) {
        try {
            String encoded = java.net.URLEncoder.encode(query, "UTF-8");
            String purity = include18Plus ? "110" : "100";
            String spec = "https://wallhaven.cc/api/v1/search?q=" + encoded + "&purity=" + purity + "&atleast=1280x720";
            HttpURLConnection wh = (HttpURLConnection) new URL(spec).openConnection();
            wh.setRequestProperty("User-Agent", "CleanYourTV/1.0");
            wh.setConnectTimeout(6000);
            wh.setReadTimeout(6000);
            if (wh.getResponseCode() == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(wh.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();
                JSONArray data = new JSONObject(sb.toString()).optJSONArray("data");
                if (data != null) {
                    for (int i = 0; i < Math.min(18, data.length()); i++) {
                        JSONObject w = data.getJSONObject(i);
                        String id = w.optString("id", "");
                        String path = w.optString("path", "");
                        if (id.isEmpty() || path.isEmpty()) continue;
                        String ext = path.endsWith(".png") ? ".png" : ".jpg";
                        org.json.JSONObject thumbs = w.optJSONObject("thumbs");
                        String thumb = thumbs != null ? thumbs.optString("large", path) : path;
                        String cat = "anime".equalsIgnoreCase(w.optString("category", "")) ? CAT_ANIME : CAT_NATURE;
                        String pur = w.optString("purity", "sfw");
                        String src = "sketchy".equals(pur) ? "Wallhaven · 16+" : "Wallhaven · HD";
                        out.put("wh_" + id, new Item(
                                "wh_" + id, query + " · #" + id, cat, src, false, path, thumb, null, "wh_" + id + ext));
                    }
                }
            }
            wh.disconnect();
        } catch (Throwable ignored) {}
    }

    private static void fetchKonachan(String tags, boolean is18Plus, Map<String, Item> out) {
        try {
            String encoded = java.net.URLEncoder.encode(tags, "UTF-8");
            String spec = "https://konachan.com/post.json?limit=15&tags=" + encoded;
            HttpURLConnection kc = (HttpURLConnection) new URL(spec).openConnection();
            kc.setRequestProperty("User-Agent", "CleanYourTV/1.0");
            kc.setConnectTimeout(6000);
            kc.setReadTimeout(6000);
            if (kc.getResponseCode() == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(kc.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();
                JSONArray arr = new JSONArray(sb.toString());
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject p = arr.getJSONObject(i);
                    int w = p.optInt("width", 0);
                    int h = p.optInt("height", 0);
                    if (w < h) continue; // landscape only for TV
                    long id = p.optLong("id", 0);
                    String fileUrl = p.optString("file_url", "");
                    String preview = p.optString("preview_url", fileUrl);
                    String rating = p.optString("rating", "s");
                    if (id == 0 || fileUrl.isEmpty()) continue;
                    if (!is18Plus && !"s".equals(rating)) continue;
                    String ext = fileUrl.endsWith(".png") ? ".png" : ".jpg";
                    String label = "e".equals(rating) ? "Konachan · 18+" : ("q".equals(rating) ? "Konachan · 16+" : "Konachan · HD");
                    out.put("kc_" + id, new Item(
                            "kc_" + id, "Anime Art #" + id, CAT_ANIME, label, false, fileUrl, preview, null, "kc_" + id + ext));
                }
            }
            kc.disconnect();
        } catch (Throwable ignored) {}
    }

    static List<Item> filter(List<Item> all, String category, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Item> out = new ArrayList<>();
        for (Item item : all) {
            boolean catOk = category == null || CAT_ALL.equals(category)
                    || (CAT_VIDEO.equals(category) && item.isVideo)
                    || (CAT_CUSTOM.equals(category) && item.localFile != null)
                    || (CAT_NATURE.equals(category) && CAT_WATER.equals(item.category))
                    || category.equals(item.category);
            if (!catOk) continue;
            if (q.isEmpty()
                    || item.title.toLowerCase(Locale.ROOT).contains(q)
                    || item.source.toLowerCase(Locale.ROOT).contains(q)) {
                out.add(item);
            }
        }
        return out;
    }

    static void downloadToPackAsync(Context ctx, Item item, String packId, DownloadProgress cb) {
        if (item.localFile != null) {
            new Thread(() -> {
                boolean ok = WallpaperPacks.copyToPack(ctx, item.localFile, packId, item.fileName);
                cb.onDone(ok, new File(WallpaperPacks.packDir(ctx, packId), item.fileName));
            }).start();
            return;
        }
        new Thread(() -> {
            File dst = new File(WallpaperPacks.packDir(ctx, packId), item.fileName);
            File tmp = null;
            HttpURLConnection conn = null;
            try {
                tmp = File.createTempFile("scene-", ".part", dst.getParentFile());
                conn = (HttpURLConnection) new URL(item.url).openConnection();
                conn.setRequestProperty("User-Agent", "BoonoryTV/1.0 (https://github.com/Bonoryhq/Boonory-TV)");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(20000);
                if (conn.getResponseCode() != 200) {
                    cb.onDone(false, dst);
                    return;
                }
                long total = conn.getContentLengthLong();
                long downloaded = 0;
                int lastPct = -1;
                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        downloaded += n;
                        if (total > 0) {
                            int pct = (int) ((downloaded * 100L) / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                cb.onProgress(pct);
                            }
                        }
                    }
                }
                if (downloaded == 0 || (total >= 0 && downloaded != total)) throw new java.io.IOException("Incomplete media");
                boolean ok = tmp.renameTo(dst) && dst.length() > 0;
                cb.onDone(ok, dst);
            } catch (Throwable e) {
                cb.onDone(false, dst);
            } finally {
                if (tmp != null) tmp.delete();
                if (conn != null) conn.disconnect();
            }
        }, "wallpaper-download").start();
    }

    private static String prettifyRepoTitle(String path) {
        String name = path.contains("/") ? path.substring(path.lastIndexOf('/') + 1) : path;
        name = name.replace(".1920x1080.mp4", "").replace(".mp4", "").replace(".webm", "")
                .replace("-", " ").replace("_", " ").trim();
        if (name.isEmpty()) return "Live Scene";
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private static String guessCategory(String label) {
        String l = label.toLowerCase(Locale.ROOT);
        if (l.contains("sea") || l.contains("ocean") || l.contains("water") || l.contains("hawaii") || l.contains("tahiti") || l.contains("kelp") || l.contains("coral")) {
            return CAT_WATER;
        }
        if (l.contains("space") || l.contains("earth") || l.contains("orbit") || l.contains("aurora") || l.contains("moon") || l.contains("iss")) {
            return CAT_SPACE;
        }
        if (l.contains("city") || l.contains("london") || l.contains("new york") || l.contains("los angeles") || l.contains("dubai") || l.contains("hong kong") || l.contains("san francisco")) {
            return CAT_CITY;
        }
        return CAT_NATURE;
    }

    private static String translateAerialLabel(String label) {
        if ("Los Angeles".equalsIgnoreCase(label)) return "Лос-Анджелес (Live)";
        if ("San Francisco".equalsIgnoreCase(label)) return "Сан-Франциско (Live)";
        if ("New York".equalsIgnoreCase(label)) return "Нью-Йорк (Live)";
        if ("London".equalsIgnoreCase(label)) return "Лондон (Live)";
        if ("Dubai".equalsIgnoreCase(label)) return "Дубай (Live)";
        if ("Hong Kong".equalsIgnoreCase(label)) return "Гонконг (Live)";
        if ("Hawaii".equalsIgnoreCase(label)) return "Гавайи (Live)";
        if ("Liwa".equalsIgnoreCase(label)) return "Пустыня Лива (Live)";
        if ("Greenland".equalsIgnoreCase(label)) return "Гренландия (Live)";
        if ("China".equalsIgnoreCase(label)) return "Китай · Горы (Live)";
        return label + " (Live)";
    }
}

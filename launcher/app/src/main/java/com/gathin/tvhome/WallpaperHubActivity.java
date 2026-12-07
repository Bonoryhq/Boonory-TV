package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Apple tvOS / Wallpaper Engine-inspired right-side panel with live preview pane,
 * instant search, parallel multi-downloads without losing D-pad focus, and pack management.
 */
public final class WallpaperHubActivity extends Activity {

    private static final String[][] FILTERS = {
            {OnlineWallpaperCatalog.CAT_ALL, "Все"},
            {OnlineWallpaperCatalog.CAT_VIDEO, "Видео"},
            {OnlineWallpaperCatalog.CAT_ANIME, "Аниме"},
            {OnlineWallpaperCatalog.CAT_NATURE, "Природа"},
            {OnlineWallpaperCatalog.CAT_CITY, "Города"},
            {OnlineWallpaperCatalog.CAT_CUSTOM, "Свои"}
    };

    private TextView tabScenes;
    private TextView tabSettings;
    private View scenesPage;
    private View settingsPage;

    private TextView targetHome;
    private TextView targetSleep;
    private TextView btnPacksManager;
    private LinearLayout filterRow;
    private EditText searchInput;
    private View catalogScroll;
    private LinearLayout catalogList;

    private FrameLayout previewCard;
    private ImageView previewImage;
    private TextView previewTitle;
    private TextView previewMeta;
    private LiveVideoLayer previewVideo;
    private String activePreviewId = "";

    private View packsManagerPage;
    private TextView packsTitle;
    private TextView btnClosePacks;
    private LinearLayout packsList;
    private EditText newPackInput;
    private TextView btnCreatePackConfirm;
    private LinearLayout settingsContainer;

    private boolean showingSettingsTab = false;
    private boolean showingPacksManager = false;
    private boolean editingHome = true;
    private boolean layoutChanged = false;
    private String activeFilter = OnlineWallpaperCatalog.CAT_ALL;
    private String searchQuery = "";
    private List<OnlineWallpaperCatalog.Item> allItems = new ArrayList<>();
    private List<OnlineWallpaperCatalog.Item> onlineSearchItems = new ArrayList<>();
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;
    private final Map<String, Integer> downloadPct = new HashMap<>();
    private final Map<String, TextView> badgeViews = new HashMap<>();
    private final ExecutorService previewLoader = Executors.newFixedThreadPool(2);
    private final LruCache<String, Bitmap> previewCache = new LruCache<>(20);

    private boolean isRu() {
        return "ru".equalsIgnoreCase(getResources().getConfiguration().getLocales().get(0).getLanguage());
    }

    private String tr(String ru, String en) {
        return isRu() ? ru : en;
    }

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_wallpaper_hub);

        findViewById(R.id.sideBackdrop).setOnClickListener(v -> finish());
        View sidePanel = findViewById(R.id.sidePanel);
        sidePanel.setOnClickListener(v -> {});
        sidePanel.setTranslationX(120f);
        sidePanel.setAlpha(0f);
        sidePanel.animate().translationX(0f).alpha(1f).setDuration(220)
                .setInterpolator(new DecelerateInterpolator()).start();

        previewCard = findViewById(R.id.previewCard);
        previewImage = findViewById(R.id.previewImage);
        previewTitle = findViewById(R.id.previewTitle);
        previewMeta = findViewById(R.id.previewMeta);
        previewVideo = new LiveVideoLayer(this, previewCard, 1);

        tabScenes = findViewById(R.id.tabScenes);
        tabSettings = findViewById(R.id.tabSettings);
        scenesPage = findViewById(R.id.scenesPage);
        settingsPage = findViewById(R.id.settingsPage);

        targetHome = findViewById(R.id.targetHome);
        targetSleep = findViewById(R.id.targetSleep);
        btnPacksManager = findViewById(R.id.btnPacksManager);
        filterRow = findViewById(R.id.filterRow);
        searchInput = findViewById(R.id.searchInput);
        catalogScroll = findViewById(R.id.catalogScroll);
        catalogList = findViewById(R.id.catalogList);

        packsManagerPage = findViewById(R.id.packsManagerPage);
        packsTitle = findViewById(R.id.packsTitle);
        btnClosePacks = findViewById(R.id.btnClosePacks);
        packsList = findViewById(R.id.packsList);
        newPackInput = findViewById(R.id.newPackInput);
        btnCreatePackConfirm = findViewById(R.id.btnCreatePackConfirm);
        settingsContainer = findViewById(R.id.settingsContainer);

        tabScenes.setText(tr("Обои", "Wallpapers"));
        tabSettings.setText(tr("Настройки", "Settings"));
        targetHome.setText(tr("Дом", "Home"));
        targetSleep.setText(tr("Сон", "Sleep"));
        searchInput.setHint(tr("🔍 Поиск по названию...", "🔍 Search scenes..."));
        btnClosePacks.setText(tr("Готово", "Done"));
        newPackInput.setHint(tr("Название нового набора...", "New pack name..."));
        btnCreatePackConfirm.setText(tr("+ Создать", "+ Create"));

        tabScenes.setOnClickListener(v -> switchTab(false));
        tabSettings.setOnClickListener(v -> switchTab(true));
        tabScenes.setOnFocusChangeListener((v, f) -> updateTopControls());
        tabSettings.setOnFocusChangeListener((v, f) -> updateTopControls());

        targetHome.setOnClickListener(v -> {
            editingHome = true;
            updateTopControls();
            refreshPacksView();
            renderList();
        });
        targetSleep.setOnClickListener(v -> {
            editingHome = false;
            updateTopControls();
            refreshPacksView();
            renderList();
        });
        targetHome.setOnFocusChangeListener((v, f) -> updateTopControls());
        targetSleep.setOnFocusChangeListener((v, f) -> updateTopControls());

        btnPacksManager.setOnClickListener(v -> togglePacksManager(!showingPacksManager));
        btnPacksManager.setOnFocusChangeListener((v, f) -> updateTopControls());

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                searchQuery = s == null ? "" : s.toString();
                renderList();
                if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
                final String q = searchQuery.trim();
                if (q.length() >= 2) {
                    pendingSearch = () -> triggerOnlineSearch(q);
                    searchHandler.postDelayed(pendingSearch, 650L);
                } else {
                    onlineSearchItems.clear();
                }
            }
        });
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                triggerOnlineSearch(searchQuery.trim());
                return true;
            }
            return false;
        });

        btnClosePacks.setOnClickListener(v -> togglePacksManager(false));
        btnClosePacks.setOnFocusChangeListener((v, f) -> stylePill(btnClosePacks, true, f));
        stylePill(btnClosePacks, true, false);

        stylePill(btnCreatePackConfirm, true, false);
        btnCreatePackConfirm.setOnFocusChangeListener((v, f) -> stylePill(btnCreatePackConfirm, true, f));
        btnCreatePackConfirm.setOnClickListener(v -> {
            String name = newPackInput.getText().toString().trim();
            if (name.isEmpty()) return;
            WallpaperPacks.PackInfo created = WallpaperPacks.createCustomPack(this, name);
            if (editingHome) WallpaperPacks.setHomePackId(this, created.id);
            else WallpaperPacks.setSleepPackId(this, created.id);
            newPackInput.setText("");
            markWallpaperChanged();
            updateTopControls();
            refreshPacksView();
            renderList();
        });

        updateTopControls();
        buildFilters();
        buildSettingsTab();

        allItems = OnlineWallpaperCatalog.curatedDefaults(this);
        renderList();
        if (!allItems.isEmpty()) showPreview(allItems.get(0));
        tabScenes.requestFocus();

        reloadCatalog();
    }

    private void reloadCatalog() {
        OnlineWallpaperCatalog.fetchCatalogAsync(this, WallpaperPacks.isNsfwEnabled(this), items -> runOnUiThread(() -> {
            allItems = items;
            renderList();
        }));
    }

    private void triggerOnlineSearch(String q) {
        if (q.isEmpty()) return;
        OnlineWallpaperCatalog.searchOnlineAsync(this, q, WallpaperPacks.isNsfwEnabled(this), items -> runOnUiThread(() -> {
            onlineSearchItems = items;
            renderList();
        }));
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (previewVideo != null) previewVideo.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (previewVideo != null) previewVideo.stop();
        previewLoader.shutdownNow();
    }

    @Override
    public void onBackPressed() {
        if (showingPacksManager) {
            togglePacksManager(false);
            return;
        }
        super.onBackPressed();
    }

    private void markWallpaperChanged() {
        if (!layoutChanged) {
            setResult(RESULT_OK, new Intent().putExtra("wallpaper_only", true));
        }
    }

    private void markLayoutChanged() {
        layoutChanged = true;
        setResult(RESULT_OK, new Intent().putExtra("wallpaper_only", false));
    }

    private void switchTab(boolean settingsTab) {
        showingSettingsTab = settingsTab;
        if (settingsTab) {
            showingPacksManager = false;
            if (previewVideo != null) previewVideo.pause();
            previewCard.setVisibility(View.INVISIBLE);
        } else if (!allItems.isEmpty()) {
            previewCard.setVisibility(View.VISIBLE);
        }
        scenesPage.setVisibility(settingsTab ? View.GONE : View.VISIBLE);
        settingsPage.setVisibility(settingsTab ? View.VISIBLE : View.GONE);
        updateTopControls();
    }

    private void togglePacksManager(boolean show) {
        showingPacksManager = show;
        filterRow.setVisibility(show ? View.GONE : View.VISIBLE);
        searchInput.setVisibility(show ? View.GONE : View.VISIBLE);
        catalogScroll.setVisibility(show ? View.GONE : View.VISIBLE);
        packsManagerPage.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            refreshPacksView();
            btnClosePacks.requestFocus();
        } else {
            updateTopControls();
            btnPacksManager.requestFocus();
        }
    }

    private String currentPackId() {
        return editingHome ? WallpaperPacks.getHomePackId(this) : WallpaperPacks.getSleepPackId(this);
    }

    private void updateTopControls() {
        styleSegment(tabScenes, !showingSettingsTab, tabScenes.hasFocus());
        styleSegment(tabSettings, showingSettingsTab, tabSettings.hasFocus());
        styleSegment(targetHome, editingHome, targetHome.hasFocus());
        styleSegment(targetSleep, !editingHome, targetSleep.hasFocus());

        String id = currentPackId();
        String title = WallpaperPacks.getPackTitle(this, id)
                .replace(" (по умолчанию)", "")
                .replace(" (отдельный)", "");
        if ("Главный набор".equals(title)) title = "Главный";
        if ("Ночной / Сон".equals(title)) title = "Ночной";
        btnPacksManager.setText(tr("Набор: ", "Pack: ") + title + " " + (showingPacksManager ? "▴" : "▾"));
        stylePill(btnPacksManager, showingPacksManager, btnPacksManager.hasFocus());
    }

    private void styleSegment(TextView tv, boolean active, boolean focused) {
        float dp = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(10f * dp);
        if (active) {
            bg.setColor(0xFFFFFFFF);
            tv.setTextColor(0xFF10131A);
        } else if (focused) {
            bg.setColor(0x33FFFFFF);
            tv.setTextColor(0xFFFFFFFF);
        } else {
            bg.setColor(Color.TRANSPARENT);
            tv.setTextColor(0xB3FFFFFF);
        }
        if (focused) bg.setStroke(Math.round(2 * dp), 0xFFFFFFFF);
        tv.setBackground(bg);
    }

    private void stylePill(TextView tv, boolean active, boolean focused) {
        float dp = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(999f);
        if (active) {
            bg.setColor(0xFFFFFFFF);
            tv.setTextColor(0xFF10131A);
        } else {
            bg.setColor(focused ? 0x33FFFFFF : 0x1AFFFFFF);
            tv.setTextColor(0xE6FFFFFF);
        }
        if (focused) bg.setStroke(Math.round(2 * dp), 0xFFFFFFFF);
        tv.setBackground(bg);
    }

    private static final String[][] FILTERS_EN = {
            {OnlineWallpaperCatalog.CAT_ALL, "All"},
            {OnlineWallpaperCatalog.CAT_VIDEO, "Video"},
            {OnlineWallpaperCatalog.CAT_ANIME, "Anime"},
            {OnlineWallpaperCatalog.CAT_NATURE, "Nature"},
            {OnlineWallpaperCatalog.CAT_CITY, "Cities"},
            {OnlineWallpaperCatalog.CAT_CUSTOM, "Local"}
    };

    private void buildFilters() {
        filterRow.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;
        String[][] filters = isRu() ? FILTERS : FILTERS_EN;
        for (int i = 0; i < filters.length; i++) {
            final String key = filters[i][0];
            final boolean active = key.equals(activeFilter);
            TextView chip = new TextView(this);
            chip.setText(filters[i][1]);
            chip.setTextSize(12f);
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setFocusable(true);
            chip.setFocusableInTouchMode(true);
            chip.setPadding(Math.round(6 * dp), Math.round(7 * dp), Math.round(6 * dp), Math.round(7 * dp));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < FILTERS.length - 1) lp.setMarginEnd(Math.round(5 * dp));
            chip.setLayoutParams(lp);
            stylePill(chip, active, false);
            chip.setOnFocusChangeListener((v, hasFocus) -> stylePill(chip, active, hasFocus));
            chip.setOnClickListener(v -> {
                activeFilter = key;
                buildFilters();
                renderList();
            });
            filterRow.addView(chip);
        }
    }

    private void refreshPacksView() {
        packsTitle.setText(editingHome ? "Наборы для Дома" : "Наборы для Сна");
        packsList.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;
        String activeId = currentPackId();
        for (WallpaperPacks.PackInfo info : WallpaperPacks.listPacks(this)) {
            boolean isCurrent = info.id.equals(activeId);
            int count = WallpaperPacks.listPackFiles(this, info.id).size();
            boolean builtIn = WallpaperPacks.isBuiltInPack(info.id);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = Math.round(8 * dp);
            row.setLayoutParams(rlp);

            TextView selectBtn = new TextView(this);
            selectBtn.setText((isCurrent ? "●  " : "○  ") + info.title + " (" + count + ")");
            selectBtn.setTextSize(14f);
            selectBtn.setTextColor(isCurrent ? 0xFFFFFFFF : 0xCCFFFFFF);
            selectBtn.setFocusable(true);
            selectBtn.setFocusableInTouchMode(true);
            selectBtn.setPadding(Math.round(14 * dp), Math.round(12 * dp), Math.round(14 * dp), Math.round(12 * dp));
            selectBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            styleCardBg(selectBtn, isCurrent, false);
            selectBtn.setOnFocusChangeListener((v, f) -> styleCardBg(selectBtn, isCurrent, f));
            selectBtn.setOnClickListener(v -> {
                if (editingHome) WallpaperPacks.setHomePackId(this, info.id);
                else WallpaperPacks.setSleepPackId(this, info.id);
                markWallpaperChanged();
                togglePacksManager(false);
                renderList();
            });
            row.addView(selectBtn);

            if (!builtIn) {
                TextView delBtn = new TextView(this);
                delBtn.setText("Удалить");
                delBtn.setTextSize(12f);
                delBtn.setTextColor(0xFFFF7B72);
                delBtn.setGravity(Gravity.CENTER);
                delBtn.setFocusable(true);
                delBtn.setFocusableInTouchMode(true);
                delBtn.setPadding(Math.round(12 * dp), Math.round(12 * dp), Math.round(12 * dp), Math.round(12 * dp));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dlp.setMarginStart(Math.round(8 * dp));
                delBtn.setLayoutParams(dlp);
                styleCardBg(delBtn, false, false);
                delBtn.setOnFocusChangeListener((v, f) -> styleCardBg(delBtn, false, f));
                delBtn.setOnClickListener(v -> {
                    WallpaperPacks.deleteCustomPack(this, info.id);
                    markWallpaperChanged();
                    updateTopControls();
                    refreshPacksView();
                    renderList();
                });
                row.addView(delBtn);
            }
            packsList.addView(row);
        }
    }

    private void renderList() {
        catalogList.removeAllViews();
        badgeViews.clear();
        List<OnlineWallpaperCatalog.Item> visible = new ArrayList<>(OnlineWallpaperCatalog.filter(allItems, activeFilter, searchQuery));
        if (!searchQuery.trim().isEmpty() && !onlineSearchItems.isEmpty()) {
            for (OnlineWallpaperCatalog.Item it : onlineSearchItems) {
                boolean dup = false;
                for (OnlineWallpaperCatalog.Item ex : visible) {
                    if (ex.id.equals(it.id)) { dup = true; break; }
                }
                if (!dup) visible.add(it);
            }
        }
        float dp = getResources().getDisplayMetrics().density;
        if (visible.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(OnlineWallpaperCatalog.CAT_CUSTOM.equals(activeFilter)
                    ? "Положите свои .mp4 или .jpg в Download, Movies или .../files/custom/"
                    : "Ничего не найдено");
            empty.setTextColor(0x8CFFFFFF);
            empty.setTextSize(14f);
            empty.setPadding(Math.round(4 * dp), Math.round(24 * dp), Math.round(4 * dp), Math.round(24 * dp));
            catalogList.addView(empty);
            return;
        }
        String packId = currentPackId();
        for (OnlineWallpaperCatalog.Item item : visible) {
            catalogList.addView(makeSceneRow(item, packId, dp));
        }
    }

    private LinearLayout makeSceneRow(OnlineWallpaperCatalog.Item item, String packId, float dp) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setPadding(Math.round(14 * dp), Math.round(11 * dp), Math.round(14 * dp), Math.round(11 * dp));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = Math.round(8 * dp);
        row.setLayoutParams(rlp);
        styleCardBg(row, false, false);
        row.setOnFocusChangeListener((v, hasFocus) -> {
            styleCardBg(row, false, hasFocus);
            if (hasFocus) showPreview(item);
        });

        TextView icon = new TextView(this);
        icon.setText(item.isVideo ? "▶" : "✦");
        icon.setTextSize(14f);
        icon.setTextColor(Color.WHITE);
        icon.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(36 * dp), Math.round(36 * dp));
        ilp.setMarginEnd(Math.round(12 * dp));
        icon.setLayoutParams(ilp);
        GradientDrawable ibg = new GradientDrawable();
        ibg.setCornerRadius(10 * dp);
        ibg.setColor(item.isVideo ? 0xFF2563EB : 0xFF2A3240);
        icon.setBackground(ibg);
        row.addView(icon);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText(item.title);
        title.setTextSize(14f);
        title.setTextColor(Color.WHITE);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(title);

        TextView sub = new TextView(this);
        sub.setText(item.source);
        sub.setTextSize(12f);
        sub.setTextColor(0x80FFFFFF);
        sub.setSingleLine(true);
        col.addView(sub);
        row.addView(col);

        TextView badge = new TextView(this);
        badge.setTextSize(12f);
        badge.setPadding(Math.round(10 * dp), Math.round(5 * dp), Math.round(10 * dp), Math.round(5 * dp));
        badgeViews.put(item.id, badge);
        updateBadge(item, packId);
        row.addView(badge);

        row.setOnClickListener(v -> toggleItemInPack(item, packId));
        return row;
    }

    private void updateBadge(OnlineWallpaperCatalog.Item item, String packId) {
        TextView badge = badgeViews.get(item.id);
        if (badge == null) return;
        boolean inPack = WallpaperPacks.packContains(this, packId, item.fileName);
        Integer pct = downloadPct.get(item.id);
        GradientDrawable bbg = new GradientDrawable();
        bbg.setCornerRadius(999f);
        if (pct != null) {
            badge.setText(pct + "%");
            badge.setTextColor(0xFFFFFFFF);
            bbg.setColor(0xFF2563EB);
        } else if (inPack) {
            badge.setText("✓");
            badge.setTextColor(0xFF86EFAC);
            bbg.setColor(0x2822C55E);
        } else {
            badge.setText("+");
            badge.setTextColor(0xCCFFFFFF);
            bbg.setColor(0x1EFFFFFF);
        }
        badge.setBackground(bbg);
    }

    private void showPreview(OnlineWallpaperCatalog.Item item) {
        if (showingSettingsTab || item == null || item.id.equals(activePreviewId)) return;
        activePreviewId = item.id;
        previewCard.setVisibility(View.VISIBLE);
        previewTitle.setText(item.title);
        previewMeta.setText((item.isVideo ? "Живое видео · " : "Фото · ") + item.source);

        // If already downloaded locally as video, play live preview immediately
        File local = item.localFile != null ? item.localFile : new File(WallpaperPacks.packDir(this, currentPackId()), item.fileName);
        if (item.isVideo && local.isFile() && local.length() > 0) {
            previewImage.setImageDrawable(null);
            previewVideo.play(local);
            return;
        }
        previewVideo.stop();

        if (!item.isVideo && local.isFile() && local.length() > 0) {
            Bitmap bmp = BitmapFactory.decodeFile(local.getAbsolutePath());
            if (bmp != null) {
                previewImage.setImageBitmap(bmp);
                return;
            }
        }

        String pUrl = item.previewUrl;
        if (pUrl == null || pUrl.isEmpty()) {
            previewImage.setImageDrawable(null);
            return;
        }
        Bitmap cached = previewCache.get(pUrl);
        if (cached != null) {
            previewImage.setImageBitmap(cached);
            return;
        }
        previewImage.setImageDrawable(null);
        final String targetId = item.id;
        previewLoader.execute(() -> {
            Bitmap bmp = fetchPreviewBitmap(pUrl);
            if (bmp != null) {
                previewCache.put(pUrl, bmp);
                runOnUiThread(() -> {
                    if (targetId.equals(activePreviewId)) previewImage.setImageBitmap(bmp);
                });
            }
        });
    }

    private static Bitmap fetchPreviewBitmap(String spec) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(spec).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(6000);
            if (conn.getResponseCode() != 200) return null;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 2;
            try (InputStream in = conn.getInputStream()) {
                return BitmapFactory.decodeStream(in, null, opts);
            }
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void toggleItemInPack(OnlineWallpaperCatalog.Item item, String packId) {
        if (downloadPct.containsKey(item.id)) return;
        if (WallpaperPacks.packContains(this, packId, item.fileName)) {
            WallpaperPacks.removeFromPack(this, packId, item.fileName);
            markWallpaperChanged();
            updateTopControls();
            updateBadge(item, packId);
            return;
        }
        downloadPct.put(item.id, 0);
        updateBadge(item, packId);
        OnlineWallpaperCatalog.downloadToPackAsync(this, item, packId, new OnlineWallpaperCatalog.DownloadProgress() {
            @Override
            public void onProgress(int percent) {
                runOnUiThread(() -> {
                    downloadPct.put(item.id, percent);
                    updateBadge(item, packId);
                });
            }

            @Override
            public void onDone(boolean ok, File file) {
                runOnUiThread(() -> {
                    downloadPct.remove(item.id);
                    if (ok) {
                        getSharedPreferences("wallpaper_rotation", MODE_PRIVATE).edit()
                                .putString(editingHome ? "image" : "sleep_image", item.fileName)
                                .putLong("changed", System.currentTimeMillis())
                                .apply();
                        markWallpaperChanged();
                        updateTopControls();
                        if (item.id.equals(activePreviewId) && item.isVideo) {
                            activePreviewId = "";
                            showPreview(item);
                        }
                        Toast.makeText(WallpaperHubActivity.this,
                                (editingHome ? "Добавлено для Дома: " : "Добавлено для Сна: ") + item.title,
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(WallpaperHubActivity.this, "Ошибка загрузки: " + item.title, Toast.LENGTH_SHORT).show();
                    }
                    updateBadge(item, packId);
                });
            }
        });
    }

    private void buildSettingsTab() {
        settingsContainer.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;
        SharedPreferences prefs = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        Config cfg = Config.load(this);

        // Section 1: Wallpapers & Audio
        settingsContainer.addView(makeSectionHeader(tr("ОБОИ И ЗВУК", "WALLPAPERS & AUDIO"), dp, false));

        final boolean[] nsfw = {WallpaperPacks.isNsfwEnabled(this)};
        settingsContainer.addView(makeSettingRow(tr("Контент 18+", "18+ Content"), nsfw[0] ? tr("Вкл", "On") : tr("Выкл", "Off"), dp, val -> {
            nsfw[0] = !nsfw[0];
            WallpaperPacks.setNsfwEnabled(this, nsfw[0]);
            val.setText((nsfw[0] ? tr("Вкл", "On") : tr("Выкл", "Off")) + "  ›");
            reloadCatalog();
        }));

        final int[] rotSteps = {1, 5, 15, 30, 60, 0};
        final int[] curRot = {WallpaperPacks.getRotationMinutes(this, cfg.wallpaperRotationMinutes)};
        settingsContainer.addView(makeSettingRow(tr("Смена обоев", "Rotation"), formatRot(curRot[0]), dp, val -> {
            int idx = 0;
            for (int i = 0; i < rotSteps.length; i++) if (rotSteps[i] == curRot[0]) idx = i;
            curRot[0] = rotSteps[(idx + 1) % rotSteps.length];
            WallpaperPacks.setRotationMinutes(this, curRot[0]);
            markWallpaperChanged();
            val.setText(formatRot(curRot[0]) + "  ›");
        }));

        final String[] curOrder = {WallpaperPacks.getRotationOrder(this, cfg.wallpaperOrder)};
        settingsContainer.addView(makeSettingRow(tr("Порядок смены", "Order"), "shuffle".equals(curOrder[0]) ? tr("Случайно", "Shuffle") : tr("По порядку", "In order"), dp, val -> {
            curOrder[0] = "shuffle".equals(curOrder[0]) ? "sequential" : "shuffle";
            WallpaperPacks.setRotationOrder(this, curOrder[0]);
            markWallpaperChanged();
            val.setText(("shuffle".equals(curOrder[0]) ? tr("Случайно", "Shuffle") : tr("По порядку", "In order")) + "  ›");
        }));

        final int[] volSteps = {0, 25, 50, 75, 100};
        final int[] homeVol = {WallpaperPacks.getHomeVolume(this)};
        settingsContainer.addView(makeSettingRow(tr("Звук видео (Дом)", "Video Sound (Home)"), homeVol[0] == 0 ? tr("Выкл", "Off") : homeVol[0] + "%", dp, val -> {
            int idx = 0;
            for (int i = 0; i < volSteps.length; i++) if (volSteps[i] == homeVol[0]) idx = i;
            homeVol[0] = volSteps[(idx + 1) % volSteps.length];
            WallpaperPacks.setHomeVolume(this, homeVol[0]);
            markWallpaperChanged();
            val.setText((homeVol[0] == 0 ? tr("Выкл", "Off") : homeVol[0] + "%") + "  ›");
        }));

        final int[] sleepVol = {WallpaperPacks.getSleepVolume(this)};
        settingsContainer.addView(makeSettingRow(tr("Звук видео (Сон)", "Video Sound (Sleep)"), sleepVol[0] == 0 ? tr("Выкл", "Off") : sleepVol[0] + "%", dp, val -> {
            int idx = 0;
            for (int i = 0; i < volSteps.length; i++) if (volSteps[i] == sleepVol[0]) idx = i;
            sleepVol[0] = volSteps[(idx + 1) % volSteps.length];
            WallpaperPacks.setSleepVolume(this, sleepVol[0]);
            markWallpaperChanged();
            val.setText((sleepVol[0] == 0 ? tr("Выкл", "Off") : sleepVol[0] + "%") + "  ›");
        }));

        // Section 2: Home Screen
        settingsContainer.addView(makeSectionHeader(tr("ГЛАВНЫЙ ЭКРАН", "HOME SCREEN"), dp, true));

        settingsContainer.addView(makeSettingRow(tr("Переставить приложения", "Reorder Apps"), tr("Док", "Dock"), dp, val -> {
            setResult(RESULT_OK, new Intent().putExtra(LauncherSettingsActivity.EXTRA_REORDER, true));
            finish();
        }));

        final int[] cols = {cfg.columns};
        settingsContainer.addView(makeSettingRow(tr("Колонок в доке", "Dock Columns"), String.valueOf(cols[0]), dp, val -> {
            cols[0] = cols[0] >= 7 ? 4 : cols[0] + 1;
            prefs.edit().putInt("columns", cols[0]).apply();
            markLayoutChanged();
            val.setText(cols[0] + "  ›");
        }));

        final boolean[] anim = {cfg.animations};
        settingsContainer.addView(makeSettingRow(tr("Анимации", "Animations"), anim[0] ? tr("Вкл", "On") : tr("Выкл", "Off"), dp, val -> {
            anim[0] = !anim[0];
            prefs.edit().putBoolean("animations", anim[0]).apply();
            markLayoutChanged();
            val.setText((anim[0] ? tr("Вкл", "On") : tr("Выкл", "Off")) + "  ›");
        }));

        final String[] fmt = {cfg.clockFormat};
        settingsContainer.addView(makeSettingRow(tr("Формат времени", "Clock Format"), formatClock(fmt[0]), dp, val -> {
            fmt[0] = "system".equals(fmt[0]) ? "24" : ("24".equals(fmt[0]) ? "12" : "system");
            prefs.edit().putString(Config.CLOCK_FORMAT_KEY, fmt[0]).apply();
            markLayoutChanged();
            val.setText(formatClock(fmt[0]) + "  ›");
        }));

        // Section 3: System
        settingsContainer.addView(makeSectionHeader(tr("СИСТЕМА", "SYSTEM"), dp, true));

        final AppUpdater.ReleaseInfo[] pendingUpdate = {null};
        final TextView[] updateValRef = {null};
        LinearLayout updateRow = makeSettingRow(tr("Обновление Boonory TV", "Boonory TV Update"),
                "v" + AppUpdater.currentVersion(this), dp, val -> {
            if (pendingUpdate[0] != null) {
                showUpdateDialog(pendingUpdate[0], val);
            } else {
                val.setText(tr("Проверка...", "Checking..."));
                AppUpdater.checkAsync(this, true, (info, cur, err) -> {
                    pendingUpdate[0] = info;
                    if (info != null) {
                        val.setText(tr("Доступна v", "v") + info.version + "  ›");
                        showUpdateDialog(info, val);
                    } else if (err != null) {
                        val.setText(tr("Ошибка сети", "Network error") + "  ›");
                    } else {
                        val.setText("v" + cur + " · " + tr("Актуально", "Up to date") + "  ›");
                        Toast.makeText(this, tr("Установлена последняя версия", "Already up to date"), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
        updateValRef[0] = (TextView) updateRow.getChildAt(1);
        settingsContainer.addView(updateRow);

        AppUpdater.checkAsync(this, false, (info, cur, err) -> {
            pendingUpdate[0] = info;
            if (updateValRef[0] != null && info != null) {
                updateValRef[0].setText(tr("Доступна v", "Available v") + info.version + "  ›");
                updateValRef[0].setTextColor(0xFF7EE787);
            }
        });

        settingsContainer.addView(makeSettingRow(tr("Настройки ТВ (Android)", "TV Settings (Android)"), tr("Открыть", "Open"), dp, val -> {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {}
        }));
    }

    private void showUpdateDialog(AppUpdater.ReleaseInfo info, TextView statusView) {
        String notes = info.notes.isEmpty() ? tr("Улучшения и исправления ошибок.", "Improvements and bug fixes.") : info.notes;
        new android.app.AlertDialog.Builder(this)
                .setTitle(tr("Доступно обновление v", "Update available v") + info.version)
                .setMessage(notes)
                .setPositiveButton(tr("Скачать и установить", "Download & Install"), (d, w) -> {
                    statusView.setText("0%");
                    AppUpdater.downloadAndInstall(this, info, new AppUpdater.DownloadCallback() {
                        @Override public void onProgress(int percent) { statusView.setText(percent + "%"); }
                        @Override public void onDone(boolean ok) {
                            statusView.setText(ok ? tr("Установка...", "Installing...") : tr("Ошибка", "Failed"));
                        }
                    });
                })
                .setNegativeButton(tr("Позже", "Later"), null)
                .show();
    }

    private TextView makeSectionHeader(String title, float dp, boolean topSpace) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(11f);
        tv.setLetterSpacing(0.12f);
        tv.setTextColor(0x73FFFFFF);
        tv.setPadding(Math.round(6 * dp), Math.round((topSpace ? 12 : 2) * dp), 0, Math.round(6 * dp));
        return tv;
    }

    private String formatRot(int min) {
        if (min <= 0) return tr("Вручную", "Manual");
        if (min >= 60) return tr("1 час", "1 hr");
        return min + tr(" мин", " min");
    }

    private String formatClock(String fmt) {
        return "12".equals(fmt) ? tr("12ч", "12h") : ("24".equals(fmt) ? tr("24ч", "24h") : tr("Системный", "System"));
    }

    private interface ValueClick {
        void onClick(TextView valueView);
    }

    private LinearLayout makeSettingRow(String titleText, String valueText, float dp, ValueClick onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setPadding(Math.round(16 * dp), Math.round(13 * dp), Math.round(16 * dp), Math.round(13 * dp));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = Math.round(8 * dp);
        row.setLayoutParams(rlp);
        styleCardBg(row, false, false);
        row.setOnFocusChangeListener((v, hasFocus) -> styleCardBg(row, false, hasFocus));

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextSize(14f);
        title.setTextColor(Color.WHITE);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(title);

        TextView val = new TextView(this);
        val.setText(valueText + "  ›");
        val.setTextSize(13f);
        val.setTextColor(0x99FFFFFF);
        row.addView(val);

        row.setOnClickListener(v -> onClick.onClick(val));
        return row;
    }

    private void styleCardBg(View view, boolean selected, boolean focused) {
        float dp = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(14 * dp);
        if (focused) {
            bg.setColor(0x2EFFFFFF);
            bg.setStroke(Math.round(2 * dp), 0xFFFFFFFF);
        } else if (selected) {
            bg.setColor(0x24FFFFFF);
            bg.setStroke(1, 0x55FFFFFF);
        } else {
            bg.setColor(0x14FFFFFF);
            bg.setStroke(1, 0x1FFFFFFF);
        }
        view.setBackground(bg);
    }
}

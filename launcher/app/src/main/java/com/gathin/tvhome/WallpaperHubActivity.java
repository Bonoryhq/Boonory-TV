package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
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
import java.util.Collections;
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
            {OnlineWallpaperCatalog.CAT_SPACE, "Космос"},
            {OnlineWallpaperCatalog.CAT_CUSTOM, "Свои"}
    };

    private TextView tabScenes;
    private TextView tabSettings;
    private TextView tabWidgets;
    private View widgetsPage;
    private WidgetPanel widgetPanel;
    private enum Page { SCENES, WIDGETS, SETTINGS }
    private Page page = Page.SCENES;
    static final String EXTRA_WIDGET_SCREEN = "widget_screen";
    private static final String EXTRA_SETTINGS = "open_launcher_settings";
    private static final int[] DOCK_OPACITIES = {100, 70, 50, 30};

    static Intent settingsIntent(Context context) {
        return new Intent(context, WallpaperHubActivity.class).putExtra(EXTRA_SETTINGS, true);
    }
    private View scenesPage;
    private View settingsPage;

    private TextView btnPacksManager;
    private LinearLayout filterRow;
    private LinearLayout audioFilterRow;
    private int audioFilter;
    private int audioGeneration;
    private final ExecutorService audioLoader = Executors.newSingleThreadExecutor();
    private EditText searchInput;
    private View catalogScroll;
    private LinearLayout catalogList;

    private FrameLayout previewCard;
    private ImageView previewImage;
    private TextView previewTitle;
    private TextView previewMeta;
    private LiveVideoLayer previewVideo;
    private String activePreviewId = "";
    private OnlineWallpaperCatalog.Item selectedPreview;
    private static final int IMPORT_MEDIA_REQUEST = 701;
    private int catalogGeneration;
    private boolean updateDownloading;

    private View packsManagerPage;
    private TextView packsTitle;
    private TextView btnClosePacks;
    private LinearLayout packsList;
    private EditText newPackInput;
    private TextView btnCreatePackConfirm;
    private LinearLayout settingsContainer;
    private View widgetSettingsReturnRow;

    private boolean showingPacksManager = false;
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
        tabWidgets = findViewById(R.id.tabWidgets);
        widgetsPage = findViewById(R.id.widgetsPage);
        tabScenes.setNextFocusRightId(R.id.tabWidgets);
        tabWidgets.setNextFocusLeftId(R.id.tabScenes);
        tabWidgets.setNextFocusRightId(R.id.tabSettings);
        tabSettings.setNextFocusLeftId(R.id.tabWidgets);
        widgetPanel = new WidgetPanel(this, findViewById(R.id.widgetControls),
                findViewById(R.id.previewContainer), this::markLayoutChanged);
        scenesPage = findViewById(R.id.scenesPage);
        settingsPage = findViewById(R.id.settingsPage);

        btnPacksManager = findViewById(R.id.btnPacksManager);
        filterRow = findViewById(R.id.filterRow);
        audioFilterRow = findViewById(R.id.audioFilterRow);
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
        searchInput.setHint(tr("🔍 Поиск по названию...", "🔍 Search scenes..."));
        btnClosePacks.setText(tr("Готово", "Done"));
        newPackInput.setHint(tr("Название нового набора...", "New pack name..."));
        btnCreatePackConfirm.setText(tr("+ Создать", "+ Create"));

        tabScenes.setOnClickListener(v -> switchTab(Page.SCENES));
        tabWidgets.setOnClickListener(v -> switchTab(Page.WIDGETS));
        tabSettings.setOnClickListener(v -> switchTab(Page.SETTINGS));
        tabWidgets.setOnFocusChangeListener((v, f) -> updateTopControls());
        tabScenes.setOnFocusChangeListener((v, f) -> updateTopControls());
        tabSettings.setOnFocusChangeListener((v, f) -> updateTopControls());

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
            WallpaperPacks.setActivePackId(this, created.id);
            newPackInput.setText("");
            markWallpaperChanged();
            updateTopControls();
            refreshPacksView();
            renderList();
            inspectLocalAudio();
        });

        updateTopControls();
        buildFilters();
        buildAudioFilters();
        buildSettingsTab();

        allItems = OnlineWallpaperCatalog.curatedDefaults(this);
        renderList();
        if (!allItems.isEmpty()) showPreview(allItems.get(0));
        if (getIntent().hasExtra(EXTRA_WIDGET_SCREEN)) {
            widgetPanel.selectScreen(getIntent().getBooleanExtra(EXTRA_WIDGET_SCREEN, false));
            switchTab(Page.WIDGETS);
            tabWidgets.requestFocus();
        } else if (getIntent().getBooleanExtra(EXTRA_SETTINGS, false)) {
            switchTab(Page.SETTINGS);
        } else {
            tabScenes.requestFocus();
        }

        reloadCatalog();
    }

    private void reloadCatalog() {
        final int generation = ++catalogGeneration;
        inspectLocalAudio();
        if (!WallpaperPacks.isNsfwEnabled(this)) {
            allItems.removeIf(item -> item.source.contains("18+"));
            onlineSearchItems.removeIf(item -> item.source.contains("18+"));
            renderList();
        }
        OnlineWallpaperCatalog.fetchCatalogAsync(this, WallpaperPacks.isNsfwEnabled(this), items -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed() || generation != catalogGeneration) return;
            allItems = items;
            renderList();
            inspectLocalAudio();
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
    protected void onResume() {
        super.onResume();
        if (page == Page.SCENES && selectedPreview != null) {
            activePreviewId = "";
            showPreview(selectedPreview);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (previewVideo != null) previewVideo.stop();
        if (widgetPanel != null) widgetPanel.setVisible(false);
        searchHandler.removeCallbacksAndMessages(null);
        previewLoader.shutdownNow();
        audioLoader.shutdownNow();
    }

    @Override
    public void onBackPressed() {
        if (showingPacksManager) {
            togglePacksManager(false);
            return;
        }
        if (page == Page.WIDGETS && widgetSettingsReturnRow != null) {
            View returnRow = widgetSettingsReturnRow;
            switchTab(Page.SETTINGS);
            returnRow.requestFocus();
            return;
        }
        super.onBackPressed();
    }

    private void markWallpaperChanged() {
        WallpaperPacks.markChanged(this);
        if (!layoutChanged) {
            setResult(RESULT_OK, new Intent().putExtra("wallpaper_only", true));
        }
    }

    private void markLayoutChanged() {
        layoutChanged = true;
        SharedPreferences settings = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        settings.edit().putLong(Config.SETTINGS_REVISION_KEY,
                settings.getLong(Config.SETTINGS_REVISION_KEY, 0L) + 1).apply();
        setResult(RESULT_OK, new Intent().putExtra("wallpaper_only", false));
    }

    private void switchTab(Page next) {
        if (page == next) return;
        // A tab chosen explicitly is not a nested trip from Settings.
        widgetSettingsReturnRow = null;
        if (showingPacksManager) togglePacksManager(false);
        page = next;
        scenesPage.setVisibility(next == Page.SCENES ? View.VISIBLE : View.GONE);
        widgetsPage.setVisibility(next == Page.WIDGETS ? View.VISIBLE : View.GONE);
        settingsPage.setVisibility(next == Page.SETTINGS ? View.VISIBLE : View.GONE);
        if (next != Page.SCENES) {
            previewVideo.stop();
            previewCard.setVisibility(View.INVISIBLE);
        } else if (selectedPreview != null) {
            activePreviewId = "";
            showPreview(selectedPreview);
        }
        widgetPanel.setVisible(next == Page.WIDGETS);
        tabWidgets.setNextFocusDownId(next == Page.WIDGETS ? widgetPanel.selectorId() : View.NO_ID);
        if (next == Page.SCENES) tabScenes.requestFocus();
        else if (next == Page.WIDGETS) tabWidgets.requestFocus();
        else tabSettings.requestFocus();
        updateTopControls();
    }

    private void togglePacksManager(boolean show) {
        showingPacksManager = show;
        filterRow.setVisibility(show ? View.GONE : View.VISIBLE);
        audioFilterRow.setVisibility(show ? View.GONE : View.VISIBLE);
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
        return WallpaperPacks.getActivePackId(this);
    }

    private void updateTopControls() {
        styleSegment(tabScenes, page == Page.SCENES, tabScenes.hasFocus());
        styleSegment(tabWidgets, page == Page.WIDGETS, tabWidgets.hasFocus());
        styleSegment(tabSettings, page == Page.SETTINGS, tabSettings.hasFocus());

        String id = currentPackId();
        String title = WallpaperPacks.getPackTitle(this, id)
                .replace(" (по умолчанию)", "")
                .replace(" (отдельный)", "");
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
            {OnlineWallpaperCatalog.CAT_SPACE, "Space"},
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
            chip.setOnFocusChangeListener((v, hasFocus) -> stylePill(chip, key.equals(activeFilter), hasFocus));
            chip.setOnClickListener(v -> {
                activeFilter = key;
                for (int j = 0; j < filterRow.getChildCount(); j++) {
                    TextView filter = (TextView) filterRow.getChildAt(j);
                    stylePill(filter, filters[j][0].equals(activeFilter), filter.hasFocus());
                }
                renderList();
            });
            filterRow.addView(chip);
        }
    }

    private void buildAudioFilters() {
        String[] labels = {tr("Любой звук", "Any audio"), tr("Со звуком", "With audio"), tr("Без звука", "Silent")};
        float dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < labels.length; i++) {
            final int mode = i;
            TextView chip = new TextView(this);
            chip.setText(labels[i]);
            chip.setTextSize(12f);
            chip.setGravity(Gravity.CENTER);
            chip.setFocusable(true);
            chip.setFocusableInTouchMode(true);
            chip.setPadding(0, Math.round(7 * dp), 0, Math.round(7 * dp));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(Math.round(5 * dp));
            audioFilterRow.addView(chip, lp);
            stylePill(chip, mode == audioFilter, false);
            chip.setOnFocusChangeListener((v, focused) -> stylePill(chip, mode == audioFilter, focused));
            chip.setOnClickListener(v -> {
                audioFilter = mode;
                for (int j = 0; j < audioFilterRow.getChildCount(); j++) {
                    TextView child = (TextView) audioFilterRow.getChildAt(j);
                    stylePill(child, j == audioFilter, child.hasFocus());
                }
                renderList();
            });
        }
    }

    private String audioLabel(OnlineWallpaperCatalog.Item item) {
        if (!item.isVideo) return "";
        switch (item.audio) {
            case PRESENT: return tr(" · Со звуком", " · Audio");
            case ABSENT: return tr(" · Без звука", " · Silent");
            default: return tr(" · Звук неизвестен", " · Audio unknown");
        }
    }

    private String creditLabel(OnlineWallpaperCatalog.Item item) {
        return item.credit.isEmpty() ? "" : "\n" + item.credit;
    }

    private void inspectLocalAudio() {
        final int generation = ++audioGeneration;
        final List<OnlineWallpaperCatalog.Item> snapshot = new ArrayList<>(allItems);
        final File dir = WallpaperPacks.packDir(this, currentPackId());
        audioLoader.execute(() -> {
            Map<OnlineWallpaperCatalog.Item, WallpaperAudio> results = new HashMap<>();
            for (OnlineWallpaperCatalog.Item item : snapshot) {
                if (Thread.currentThread().isInterrupted()) return;
                if (!item.isVideo) continue;
                File local = item.localFile != null ? item.localFile : new File(dir, item.fileName);
                WallpaperAudio status = local.isFile() ? WallpaperAudioProbe.inspect(local) : item.verifiedAudio;
                results.put(item, status);
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || generation != audioGeneration) return;
                for (Map.Entry<OnlineWallpaperCatalog.Item, WallpaperAudio> result : results.entrySet()) {
                    result.getKey().audio = result.getValue();
                }
                renderList();
                refreshSelectedPreview();
            });
        });
    }

    private void refreshPacksView() {
        packsTitle.setText(tr("Мои наборы обоев", "My wallpaper packs"));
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
                WallpaperPacks.setActivePackId(this, info.id);
                markWallpaperChanged();
                refreshSelectedPreview();
                togglePacksManager(false);
                renderList();
                inspectLocalAudio();
            });
            row.addView(selectBtn);

            if (!builtIn) {
                TextView delBtn = new TextView(this);
                delBtn.setText(tr("Удалить", "Delete"));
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
                    if (downloadPct.keySet().stream().anyMatch(key -> key.startsWith(info.id + "|"))) {
                        Toast.makeText(this, tr("Дождитесь завершения загрузок", "Wait for downloads to finish"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    android.app.AlertDialog confirmDelete = new android.app.AlertDialog.Builder(this)
                            .setTitle(tr("Удалить набор?", "Delete pack?"))
                            .setMessage(info.title + " · " + count + " " + tr("файлов", "files"))
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(tr("Удалить", "Delete"), (dialog, which) -> {
                                WallpaperPacks.deleteCustomPack(this, info.id);
                                markWallpaperChanged();
                                updateTopControls();
                                refreshPacksView();
                                renderList();
                                btnClosePacks.requestFocus();
                            }).create();
                    // A TV remote commonly repeats OK; default focus must never be destructive.
                    confirmDelete.setOnShowListener(dialog ->
                            confirmDelete.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).requestFocus());
                    confirmDelete.show();
                });
                row.addView(delBtn);
            }
            packsList.addView(row);
        }
    }

    private void renderList() {
        View focus = getCurrentFocus();
        Object focusedId = focus != null && focus.getParent() == catalogList ? focus.getTag() : null;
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
        visible.removeIf(item -> !item.audio.matches(audioFilter, item.isVideo));
        if (selectedPreview != null && visible.stream().noneMatch(it -> it.id.equals(activePreviewId))) {
            activePreviewId = "";
            selectedPreview = null;
            previewVideo.stop();
            previewCard.setVisibility(View.INVISIBLE);
        }
        float dp = getResources().getDisplayMetrics().density;
        if (OnlineWallpaperCatalog.CAT_CUSTOM.equals(activeFilter)) {
            TextView importButton = new TextView(this);
            importButton.setText(tr("+ Импортировать файл", "+ Import media file"));
            importButton.setTextSize(14f);
            importButton.setTextColor(Color.WHITE);
            importButton.setPadding(Math.round(14 * dp), Math.round(12 * dp), Math.round(14 * dp), Math.round(12 * dp));
            importButton.setFocusable(true);
            styleCardBg(importButton, false, false);
            importButton.setOnFocusChangeListener((v, focused) -> styleCardBg(v, false, focused));
            importButton.setOnClickListener(v -> openMediaPicker());
            catalogList.addView(importButton);
        }
        if (visible.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(OnlineWallpaperCatalog.CAT_CUSTOM.equals(activeFilter)
                    ? tr("Поместите файлы в .../files/custom/", "Copy media into .../files/custom/")
                    : tr("Ничего не найдено", "No scenes found"));
            empty.setTextColor(0x8CFFFFFF);
            empty.setTextSize(14f);
            empty.setPadding(Math.round(4 * dp), Math.round(24 * dp), Math.round(4 * dp), Math.round(24 * dp));
            catalogList.addView(empty);
            return;
        }
        String packId = currentPackId();
        for (OnlineWallpaperCatalog.Item item : visible) {
            LinearLayout row = makeSceneRow(item, packId, dp);
            catalogList.addView(row);
            if (item.id.equals(focusedId)) row.requestFocus();
        }
    }

    private void openMediaPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        try {
            startActivityForResult(intent, IMPORT_MEDIA_REQUEST);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, tr("Нет файлового менеджера. Используйте папку custom.", "No file picker. Use the custom folder."), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != IMPORT_MEDIA_REQUEST || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final android.net.Uri uri = data.getData();
        new Thread(() -> {
            File tmp = null;
            boolean ok = false;
            try {
                String name = "";
                try (android.database.Cursor cursor = getContentResolver().query(uri,
                        new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
                }
                if (name == null) name = "";
                name = name.replace('/', '_').replace('\\', '_').trim();
                File type = new File(name);
                if (!WallpaperPacks.isImageFile(type) && !WallpaperPacks.isVideoFile(type)) {
                    throw new java.io.IOException("Unsupported media");
                }
                File dir = WallpaperPacks.customMediaDir(this);
                File dst = new File(dir, name);
                if (dst.exists()) dst = new File(dir, java.util.UUID.randomUUID() + "_" + name);
                tmp = File.createTempFile("import-", ".part", dir);
                long length = 0;
                try (InputStream in = getContentResolver().openInputStream(uri);
                     java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
                    if (in == null) throw new java.io.IOException("Cannot read media");
                    byte[] bytes = new byte[32768];
                    int n;
                    while ((n = in.read(bytes)) != -1) {
                        length += n;
                        if (length > 250L * 1024 * 1024) throw new java.io.IOException("Media too large");
                        out.write(bytes, 0, n);
                    }
                }
                ok = length > 0 && tmp.renameTo(dst);
            } catch (Exception ignored) {
            } finally {
                if (tmp != null) tmp.delete();
            }
            boolean imported = ok;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(this, imported ? tr("Файл импортирован", "File imported")
                        : tr("Не удалось импортировать файл (до 250 МБ)", "Import failed (250 MB limit)"), Toast.LENGTH_LONG).show();
                if (imported) reloadCatalog();
            });
        }, "wallpaper-import").start();
    }

    private LinearLayout makeSceneRow(OnlineWallpaperCatalog.Item item, String packId, float dp) {
        LinearLayout row = new LinearLayout(this);
        row.setTag(item.id);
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
        sub.setText(item.source + audioLabel(item));
        sub.setTextSize(12f);
        sub.setTextColor(0x80FFFFFF);
        sub.setSingleLine(true);
        col.addView(sub);
        row.addView(col);

        TextView badge = new TextView(this);
        badge.setTextSize(12f);
        badge.setPadding(Math.round(10 * dp), Math.round(5 * dp), Math.round(10 * dp), Math.round(5 * dp));
        badgeViews.put(packId + "|" + item.id, badge);
        updateBadge(item, packId);
        row.addView(badge);

        row.setOnClickListener(v -> toggleItemInPack(item, packId));
        return row;
    }

    private void updateBadge(OnlineWallpaperCatalog.Item item, String packId) {
        TextView badge = badgeViews.get(packId + "|" + item.id);
        if (badge == null) return;
        boolean inPack = WallpaperPacks.packContains(this, packId, item.fileName);
        Integer pct = downloadPct.get(packId + "|" + item.id);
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

    private void refreshSelectedPreview() {
        if (selectedPreview != null) {
            activePreviewId = "";
            showPreview(selectedPreview);
        }
    }

    private void showPreview(OnlineWallpaperCatalog.Item item) {
        if (page != Page.SCENES || item == null || item.id.equals(activePreviewId)) return;
        activePreviewId = item.id;
        selectedPreview = item;
        previewCard.setVisibility(View.VISIBLE);
        previewTitle.setText(item.title);
        previewMeta.setText((item.isVideo ? tr("Живое видео · ", "Live video · ") : tr("Фото · ", "Photo · ")) + item.source + audioLabel(item) + creditLabel(item));

        // If already downloaded locally as video, play live preview immediately
        File local = item.localFile != null ? item.localFile : new File(WallpaperPacks.packDir(this, currentPackId()), item.fileName);
        if (item.isVideo && local.isFile() && local.length() > 0) {
            previewImage.setImageDrawable(null);
            previewVideo.setVolume(WallpaperPacks.getVolume(this));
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
            previewMeta.setText(tr("Предпросмотр после загрузки · ", "Preview after download · ") + item.source + audioLabel(item) + creditLabel(item));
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
                    if (page == Page.SCENES && targetId.equals(activePreviewId)) previewImage.setImageBitmap(bmp);
                });
            }
        });
    }

    private static Bitmap fetchPreviewBitmap(String spec) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(spec).openConnection();
            conn.setRequestProperty("User-Agent", "BoonoryTV/1.0 (https://github.com/Bonoryhq/Boonory-TV)");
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
        final String downloadKey = packId + "|" + item.id;
        if (downloadPct.containsKey(downloadKey)) return;
        if (WallpaperPacks.packContains(this, packId, item.fileName)) {
            WallpaperPacks.removeFromPack(this, packId, item.fileName);
            inspectLocalAudio();
            markWallpaperChanged();
            updateTopControls();
            updateBadge(item, packId);
            return;
        }
        downloadPct.put(downloadKey, 0);
        updateBadge(item, packId);
        OnlineWallpaperCatalog.downloadToPackAsync(this, item, packId, new OnlineWallpaperCatalog.DownloadProgress() {
            @Override
            public void onProgress(int percent) {
                runOnUiThread(() -> {
                    downloadPct.put(downloadKey, percent);
                    updateBadge(item, packId);
                });
            }

            @Override
            public void onDone(boolean ok, File file) {
                runOnUiThread(() -> {
                    downloadPct.remove(downloadKey);
                    if (ok) {
                        String activePack = WallpaperPacks.getActivePackId(WallpaperHubActivity.this);
                        if (packId.equals(activePack)) {
                            getSharedPreferences("wallpaper_rotation", MODE_PRIVATE).edit()
                                    .putString("image", item.fileName)
                                    .putLong("changed", System.currentTimeMillis())
                                    .apply();
                        }
                        WallpaperPacks.markChanged(WallpaperHubActivity.this);
                    }
                    if (isFinishing() || isDestroyed()) return;
                    if (ok) {
                        if (!layoutChanged) setResult(RESULT_OK, new Intent().putExtra("wallpaper_only", true));
                        updateTopControls();
                        if (packId.equals(currentPackId()) && item.id.equals(activePreviewId) && item.isVideo) {
                            activePreviewId = "";
                            showPreview(item);
                        }
                        Toast.makeText(WallpaperHubActivity.this,
                                tr("Добавлено: ", "Added: ") + item.title,
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(WallpaperHubActivity.this, tr("Ошибка загрузки: ", "Download failed: ") + item.title, Toast.LENGTH_SHORT).show();
                    }
                    updateBadge(item, packId);
                    if (ok) inspectLocalAudio();
                });
            }
        });
    }

    private void buildSettingsTab() {
        settingsContainer.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;
        SharedPreferences prefs = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        Config cfg = Config.load(this);

        // Put dock controls first: the D-pad reaches them directly from the Settings tab.
        settingsContainer.addView(makeSectionHeader(tr("ДОК", "DOCK"), dp, false));
        addIntSetting(tr("Колонок в доке", "Dock Columns"), "columns",
                new int[]{4, 5, 6, 7}, c -> c.columns, "", prefs, cfg, dp);
        addIntSetting(getString(R.string.rows_below_dock_label), Config.ROWS_BELOW_DOCK_KEY,
                new int[]{0, 1, 2, 3}, c -> c.rowsBelowDock, "", prefs, cfg, dp);
        addIntSetting(getString(R.string.dock_opacity_label), Config.DOCK_OPACITY_KEY,
                DOCK_OPACITIES, c -> c.dockOpacity, "%", prefs, cfg, dp);

        // Wallpapers & Audio
        settingsContainer.addView(makeSectionHeader(tr("ОБОИ И ЗВУК", "WALLPAPERS & AUDIO"), dp, true));
        settingsContainer.addView(makeSettingRow(getString(R.string.wallpaper_label),
                themeWallpaperValue(prefs), dp, val -> showThemeWallpaperPicker(prefs, val)));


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
        final int[] volume = {WallpaperPacks.getVolume(this)};
        settingsContainer.addView(makeSettingRow(tr("Звук видео", "Video Sound"), volume[0] == 0 ? tr("Выкл", "Off") : volume[0] + "%", dp, val -> {
            int idx = 0;
            for (int i = 0; i < volSteps.length; i++) if (volSteps[i] == volume[0]) idx = i;
            volume[0] = volSteps[(idx + 1) % volSteps.length];
            WallpaperPacks.setVolume(this, volume[0]);
            markWallpaperChanged();
            val.setText((volume[0] == 0 ? tr("Выкл", "Off") : volume[0] + "%") + "  ›");
        }));

        // Section 2: Home Screen
        settingsContainer.addView(makeSectionHeader(tr("ГЛАВНЫЙ ЭКРАН", "HOME SCREEN"), dp, true));

        final TextView[] advancedValue = {null};
        settingsContainer.addView(makeSettingRow(tr("Анимации", "Animations"), onOff(cfg.animations), dp, val -> {
            boolean enabled = !Config.load(this).animations;
            SharedPreferences.Editor edit = prefs.edit().putBoolean("animations", enabled);
            if (!enabled) edit.putBoolean("advanced_effects", false);
            edit.apply();
            markLayoutChanged();
            setRowValue(val, onOff(enabled));
            setRowValue(advancedValue[0], advancedEffectsValue());
        }));
        LinearLayout advancedRow = makeSettingRow(getString(R.string.advanced_effects), advancedEffectsValue(), dp, val -> {
            Config current = Config.load(this);
            if (!current.animations) {
                Toast.makeText(this, tr("Сначала включите анимации", "Turn on animations first"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (current.advancedEffects) {
                prefs.edit().putBoolean("advanced_effects", false).apply();
                markLayoutChanged();
                setRowValue(val, advancedEffectsValue());
            } else {
                new AlertDialog.Builder(this).setTitle(R.string.advanced_effects)
                        .setMessage(R.string.advanced_effects_warning)
                        .setPositiveButton(R.string.enable, (d, w) -> {
                            if (!Config.load(this).animations) return;
                            prefs.edit().putBoolean("advanced_effects", true).apply();
                            markLayoutChanged();
                            setRowValue(val, advancedEffectsValue());
                        })
                        .setNegativeButton(android.R.string.cancel, null).show();
            }
        });
        advancedValue[0] = (TextView) advancedRow.getChildAt(1);
        settingsContainer.addView(advancedRow);

        final String[] fmt = {cfg.clockFormat};
        settingsContainer.addView(makeSettingRow(tr("Формат времени", "Clock Format"), formatClock(fmt[0]), dp, val -> {
            fmt[0] = "system".equals(fmt[0]) ? "24" : ("24".equals(fmt[0]) ? "12" : "system");
            prefs.edit().putString(Config.CLOCK_FORMAT_KEY, fmt[0]).apply();
            markLayoutChanged();
            val.setText(formatClock(fmt[0]) + "  ›");
        }));

        String curCity = WeatherWidget.getManualCity(this);
        settingsContainer.addView(makeSettingRow(tr("Город погоды", "Weather City"),
                curCity.isEmpty() ? tr("Авто", "Auto") : curCity, dp, val -> showCityDialog(val)));

        settingsContainer.addView(makeSettingRow(getString(R.string.widgets_home),
                tr("Открыть", "Open"), dp, val -> showWidgetSettings(false, (View) val.getParent())));
        settingsContainer.addView(makeSettingRow(getString(R.string.widgets_sleep),
                tr("Открыть", "Open"), dp, val -> showWidgetSettings(true, (View) val.getParent())));

        // System
        settingsContainer.addView(makeSectionHeader(tr("СИСТЕМА", "SYSTEM"), dp, true));
        settingsContainer.addView(makeSettingRow(tr("Кнопки пульта", "Remote buttons"),
                tr("Настроить", "Configure"), dp,
                val -> new HomeButtonDialog(this, cfg, isRu()).show(previewLoader)));
        if (cfg.openOnStartChoice) {
            settingsContainer.addView(makeSettingRow(getString(R.string.open_on_start_label),
                    openOnStartLabel(prefs), dp, val -> showOpenOnStartPicker(prefs, val)));
        }
        final boolean[] hdmiWatch = {HdmiSignalWatch.isEnabled(this, cfg)};
        settingsContainer.addView(makeSettingRow(tr("HDMI без сигнала → Домой", "HDMI no signal → Home"),
                onOff(hdmiWatch[0]), dp, val -> {
            hdmiWatch[0] = !hdmiWatch[0];
            prefs.edit().putBoolean(Config.HDMI_NO_SIGNAL_HOME_KEY, hdmiWatch[0]).apply();
            HdmiSignalWatch.setEnabled(hdmiWatch[0]);
            val.setText(onOff(hdmiWatch[0]));
        }));
        settingsContainer.addView(makeSettingRow(getString(R.string.home_settings),
                tr("Открыть", "Open"), dp, val -> openSettingsActivity(new Intent(this, HomeSettingsActivity.class))));
        settingsContainer.addView(makeSettingRow(getString(R.string.screen_mirroring),
                tr("Открыть", "Open"), dp,
                val -> openSettingsActivity(new Intent(this, ScreenMirroringActivity.class))));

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

        settingsContainer.addView(makeSettingRow(tr("Настройки ТВ (Android)", "TV Settings (Android)"),
                tr("Открыть", "Open"), dp, val -> openSettingsActivity(SystemSettings.intent(this, Settings.ACTION_SETTINGS))));
        settingsContainer.addView(makeSettingRow(getString(R.string.follow_theme), "", dp, val -> {
            if (!hasOnTvChoices(prefs)) return;
            new AlertDialog.Builder(this).setTitle(R.string.follow_theme)
                    .setMessage(R.string.follow_theme_hint)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        prefs.edit().remove("columns").remove(Config.ROWS_BELOW_DOCK_KEY).remove("animations")
                                .remove("advanced_effects").remove(Config.WALLPAPER_CHOICE_KEY)
                                .remove(Config.DOCK_OPACITY_KEY).remove(Config.CLOCK_FORMAT_KEY)
                                .remove(Config.HDMI_NO_SIGNAL_HOME_KEY)
                                .remove(OpenOnStart.KEY).apply();
                        markLayoutChanged();
                        buildSettingsTab();
                        settingsContainer.getChildAt(settingsContainer.getChildCount() - 1).requestFocus();
                    }).setNegativeButton(android.R.string.cancel, null).show();
        }));
        linkSettingsFocus();
    }

    private void showWidgetSettings(boolean sleep, View returnRow) {
        widgetPanel.selectScreen(sleep);
        switchTab(Page.WIDGETS);
        widgetSettingsReturnRow = returnRow;
        View selector = widgetsPage.findViewById(widgetPanel.selectorId());
        if (selector != null) selector.requestFocus();
    }

    private String onOff(boolean enabled) {
        return enabled ? tr("Вкл", "On") : tr("Выкл", "Off");
    }

    private String advancedEffectsValue() {
        Config config = Config.load(this);
        return config.animations ? onOff(config.advancedEffects)
                : tr("Нужны анимации", "Requires animations");
    }

    private void setRowValue(TextView view, String value) {
        view.setText(value + "  ›");
    }

    private void addIntSetting(String title, String key, int[] values,
            java.util.function.ToIntFunction<Config> getter, String suffix, SharedPreferences prefs, Config config, float dp) {
        settingsContainer.addView(makeSettingRow(title, getter.applyAsInt(config) + suffix, dp, val -> {
            int current = getter.applyAsInt(Config.load(this));
            String[] labels = new String[values.length];
            int selected = -1;
            for (int i = 0; i < values.length; i++) {
                labels[i] = values[i] + suffix;
                if (values[i] == current) selected = i;
            }
            new AlertDialog.Builder(this).setTitle(title)
                    .setSingleChoiceItems(labels, selected, (dialog, index) -> {
                        dialog.dismiss();
                        if (current == values[index]) return;
                        prefs.edit().putInt(key, values[index]).apply();
                        markLayoutChanged();
                        setRowValue(val, labels[index]);
                    }).setNegativeButton(android.R.string.cancel, null).show();
        }));
    }

    private void linkSettingsFocus() {
        View previous = tabSettings;
        for (int i = 0; i < settingsContainer.getChildCount(); i++) {
            View row = settingsContainer.getChildAt(i);
            if (!row.isFocusable()) continue;
            row.setId(View.generateViewId());
            previous.setNextFocusDownId(row.getId());
            row.setNextFocusUpId(previous.getId());
            previous = row;
        }
    }

    private String themeWallpaperValue(SharedPreferences prefs) {
        String current = prefs.getString(Config.WALLPAPER_CHOICE_KEY, null);
        return "none".equals(current) ? getString(R.string.wallpaper_none)
                : current != null ? current : getString(R.string.wallpaper_theme_default);
    }

    private void showThemeWallpaperPicker(SharedPreferences prefs, TextView value) {
        File dir = Config.dir(this);
        List<File> images = new ArrayList<>(WallpaperRotation.images(
                dir == null ? null : new File(dir, "wallpapers")));
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) images.add(0, single);
        String[] labels = new String[images.size() + 1];
        String current = prefs.getString(Config.WALLPAPER_CHOICE_KEY, null);
        int selected = "none".equals(current) ? images.size() : -1;
        for (int i = 0; i < images.size(); i++) {
            labels[i] = images.get(i).getName();
            if (labels[i].equals(current)) selected = i;
        }
        labels[images.size()] = getString(R.string.wallpaper_none);
        new AlertDialog.Builder(this).setTitle(R.string.wallpaper_label)
                .setSingleChoiceItems(labels, selected, (d, i) -> {
                    d.dismiss();
                    prefs.edit().putString(Config.WALLPAPER_CHOICE_KEY,
                            i == images.size() ? "none" : labels[i]).apply();
                    markLayoutChanged();
                    setRowValue(value, themeWallpaperValue(prefs));
                })
                .setNeutralButton(R.string.wallpaper_theme_default, (d, w) -> {
                    prefs.edit().remove(Config.WALLPAPER_CHOICE_KEY).apply();
                    markLayoutChanged();
                    setRowValue(value, themeWallpaperValue(prefs));
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private boolean hasOnTvChoices(SharedPreferences prefs) {
        return prefs.contains("columns") || prefs.contains(Config.ROWS_BELOW_DOCK_KEY)
                || prefs.contains("animations") || prefs.contains("advanced_effects")
                || prefs.contains(Config.WALLPAPER_CHOICE_KEY) || prefs.contains(Config.DOCK_OPACITY_KEY)
                || prefs.contains(Config.CLOCK_FORMAT_KEY) || prefs.contains(OpenOnStart.KEY);
    }

    private void openSettingsActivity(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }

    /** Off, then every app with a TV entry point by name. Saved at once; it is read on the next boot. */
    private void showOpenOnStartPicker(SharedPreferences prefs, TextView value) {
        PackageManager pm = getPackageManager();
        List<String[]> apps = new ArrayList<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(tv, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean seen = false;
            for (String[] a : apps) seen |= a[1].equals(pkg);
            if (!seen) apps.add(new String[]{r.loadLabel(pm).toString(), pkg});
        }
        Collections.sort(apps, (a, b) -> a[0].compareToIgnoreCase(b[0]));
        String[] labels = new String[apps.size() + 1];
        labels[0] = getString(R.string.off);
        String current = prefs.getString(OpenOnStart.KEY, "");
        int checked = 0;
        for (int i = 0; i < apps.size(); i++) {
            labels[i + 1] = apps.get(i)[0];
            if (apps.get(i)[1].equals(current)) checked = i + 1;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.open_on_start_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 0) prefs.edit().remove(OpenOnStart.KEY).apply();
                    else {
                        OpenOnStart.skipThisBoot(this);
                        prefs.edit().putString(OpenOnStart.KEY, apps.get(which - 1)[1]).apply();
                    }
                    markLayoutChanged();
                    setRowValue(value, openOnStartLabel(prefs));
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** The picked app's name, its package when it is gone, or Off. */
    private String openOnStartLabel(SharedPreferences prefs) {
        String pkg = prefs.getString(OpenOnStart.KEY, "");
        if (pkg.isEmpty()) return getString(R.string.off);
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private void showCityDialog(TextView valView) {
        EditText input = new EditText(this);
        input.setHint(tr("Например: Лабинск, Москва, London", "e.g. Labinsk, London, Tokyo"));
        input.setText(WeatherWidget.getManualCity(this));
        input.setSingleLine(true);
        new android.app.AlertDialog.Builder(this)
                .setTitle(tr("Город погоды", "Weather City"))
                .setView(input)
                .setPositiveButton(tr("Найти и сохранить", "Search & Save"), (d, w) -> {
                    String q = input.getText().toString().trim();
                    if (q.isEmpty()) return;
                    valView.setText(tr("Поиск...", "Searching...") + "  ›");
                    WeatherWidget.searchCityAsync(q, isRu(), (city, lat, lon) -> {
                        if (city != null && lat != null && lon != null) {
                            WeatherWidget.setManualLocation(this, city, lat, lon);
                            markLayoutChanged();
                            valView.setText(city + "  ›");
                        } else {
                            String prev = WeatherWidget.getManualCity(this);
                            valView.setText((prev.isEmpty() ? tr("Авто", "Auto") : prev) + "  ›");
                            Toast.makeText(this, tr("Город не найден", "City not found"), Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNeutralButton(tr("Авто (геолокация)", "Auto (GPS/IP)"), (d, w) -> {
                    WeatherWidget.setManualLocation(this, null, null, null);
                    markLayoutChanged();
                    valView.setText(tr("Авто", "Auto") + "  ›");
                })
                .setNegativeButton(tr("Отмена", "Cancel"), null)
                .show();
    }

    private void showUpdateDialog(AppUpdater.ReleaseInfo info, TextView statusView) {
        if (updateDownloading || isFinishing() || isDestroyed()) return;
        String notes = info.notes.isEmpty() ? tr("Улучшения и исправления ошибок.", "Improvements and bug fixes.") : info.notes;
        new android.app.AlertDialog.Builder(this)
                .setTitle(tr("Доступно обновление v", "Update available v") + info.version)
                .setMessage(notes)
                .setPositiveButton(tr("Скачать и установить", "Download & Install"), (d, w) -> {
                    if (!getPackageManager().canRequestPackageInstalls()) {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    android.net.Uri.parse("package:" + getPackageName())));
                            statusView.setText(tr("Разрешите установку и повторите", "Allow installs and retry"));
                        } catch (Exception e) {
                            statusView.setText(tr("Установка недоступна", "Install unavailable"));
                        }
                        return;
                    }
                    updateDownloading = true;
                    statusView.setText("0%");
                    AppUpdater.downloadAndInstall(this, info, new AppUpdater.DownloadCallback() {
                        @Override public void onProgress(int percent) { statusView.setText(percent + "%"); }
                        @Override public void onDone(boolean ok) {
                            updateDownloading = false;
                            statusView.setText(ok ? tr("Подтвердите установку", "Confirm installation") : tr("Обновление не установлено", "Update failed"));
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

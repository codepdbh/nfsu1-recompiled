package com.nfsu1.androidevolved;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Launcher in the style of the MW and Carbon ports: game files and Play on the left, options on the
 * right (Vulkan driver, resolution, frame cap, widescreen, compatibility).
 */
public final class LauncherActivity extends Activity {
    private static final int REQUEST_DRIVER_ZIP = 45, REQUEST_DRIVER_PROBE = 46;
    // Launcher accent: Underground orange/red (the NFSU2 port is green).
    private static final int ACCENT = 0xFFFF7A1A;
    private static final String[] APP_LANGUAGES = {"en", "de", "es"};
    private static final int[] APP_LANGUAGE_LABELS = {
            R.string.launcher_native_english, R.string.launcher_native_german,
            R.string.launcher_native_spanish
    };
    // Guest language names also identify the original LANGUAGES/<name>.bin files.
    private enum GameLanguage {
        SPANISH("Spanish", R.string.launcher_language_spanish),
        ENGLISH("English", R.string.launcher_language_english),
        FRENCH("French", R.string.launcher_language_french),
        GERMAN("German", R.string.launcher_language_german),
        ITALIAN("Italian", R.string.launcher_language_italian),
        DUTCH("Dutch", R.string.launcher_language_dutch),
        SWEDISH("Swedish", R.string.launcher_language_swedish),
        KOREAN("Korean", R.string.launcher_language_korean),
        CHINESE("Chinese", R.string.launcher_language_chinese);

        final String guestName;
        final int label;

        GameLanguage(String guestName, int label) {
            this.guestName = guestName;
            this.label = label;
        }
    }

    private LinearLayout checksList, optionsList;
    private TextView status;
    private Button play, access;
    private boolean playAfterProbe, checkingUpdates, resumed;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLanguage.wrap(base));
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        setContentView(buildScreen());
        checkUpdates(false);
        String updated = ReleaseUpdates.pendingWhatsNew(this);
        if (updated != null) showWhatsNew(updated);
    }

    /** First launch after an update: the installed version's release notes from GitHub. */
    private void showWhatsNew(String version) {
        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(getString(R.string.launcher_updated_title, version))
                .setMessage(R.string.launcher_release_loading)
                .setPositiveButton(R.string.launcher_ok, (d, which) -> ReleaseUpdates.whatsNewSeen(this))
                .setNeutralButton(R.string.launcher_github_view, (d, which) -> {
                    ReleaseUpdates.whatsNewSeen(this);
                    openUrl(Uri.parse("https://github.com/codepdbh/nfsu1-recompiled/releases/tag/v" + Uri.encode(version)));
                })
                .setOnCancelListener(d -> ReleaseUpdates.whatsNewSeen(this))
                .show();
        ReleaseUpdates.releaseNotes(this, version, notes -> {
            if (!dialog.isShowing()) return;
            // In the app, skip the download/install preamble of the release page.
            int start = notes == null ? -1 : notes.indexOf("Novedades");
            if (start > 0) notes = notes.substring(start);
            dialog.setMessage(notes != null ? notes
                    : getString(R.string.launcher_release_unavailable));
        });
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        refresh();
        String crash = Diagnostics.unreportedCrash(this);
        if (crash != null) {
            Diagnostics.acknowledgeCrashes(this);
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(R.string.launcher_crash_title).setMessage(getString(R.string.launcher_crash_prompt, crash))
                    .setPositiveButton(R.string.launcher_report_github, (dialog, which) -> prepareReport(crash))
                    .setNegativeButton(R.string.launcher_not_now, null).show();
        }
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
    }

    // ---- Screen ------------------------------------------------------------------------------------------

    private View buildScreen() {
        FrameLayout screen = new FrameLayout(this);
        screen.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xFF0E0604, 0xFF2E0B05, 0xFF0E0604}));
        LinearLayout columns = new LinearLayout(this);
        columns.setPadding(dp(24), dp(10), dp(24), dp(10));
        screen.addView(columns, new FrameLayout.LayoutParams(-1, -1));

        // Left: logo, game files and Play.
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        ScrollView leftScroll = new ScrollView(this);
        leftScroll.setFillViewport(true);
        leftScroll.addView(left);
        columns.addView(leftScroll, new LinearLayout.LayoutParams(0, -1, 1.1f));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.icono);
        logo.setAdjustViewBounds(true);
        header.addView(logo, new LinearLayout.LayoutParams(dp(76), dp(76)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(14), 0, 0, 0);
        titles.addView(label(getString(R.string.launcher_game_title), 18, Color.WHITE, true));
        titles.addView(label(getString(R.string.launcher_subtitle), 12, 0x99FFFFFF, false));
        header.addView(titles);
        left.addView(header, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout card = card();
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.topMargin = dp(8);
        left.addView(card, cardParams);
        card.addView(label(getString(R.string.launcher_game_files), 12, ACCENT, true));
        status = label("", 13, 0xDDFFFFFF, false);
        status.setPadding(0, dp(4), 0, dp(6));
        card.addView(status);
        checksList = new LinearLayout(this);
        checksList.setOrientation(LinearLayout.VERTICAL);
        card.addView(checksList);

        play = actionButton(getString(R.string.launcher_play), true);
        play.setOnClickListener(view -> play());
        LinearLayout.LayoutParams playParams = new LinearLayout.LayoutParams(-1, dp(54));
        playParams.topMargin = dp(8);
        left.addView(play, playParams);

        access = actionButton(getString(R.string.launcher_allow_access), false);
        access.setOnClickListener(view -> requestAccess());
        LinearLayout.LayoutParams accessParams = new LinearLayout.LayoutParams(-1, -2);
        access.setMinHeight(dp(46));
        accessParams.topMargin = dp(10);
        left.addView(access, accessParams);

        Button channel = actionButton(getString(R.string.launcher_developer_channel), false);
        channel.setOnClickListener(view -> openChannel());
        LinearLayout.LayoutParams channelParams = new LinearLayout.LayoutParams(-1, -2);
        channel.setMinHeight(dp(46));
        channelParams.topMargin = dp(10);
        left.addView(channel, channelParams);

        // Right: options.
        LinearLayout right = card();
        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(0, -1, 1f);
        rightParams.leftMargin = dp(24);
        columns.addView(right, rightParams);
        right.addView(label(getString(R.string.launcher_options), 12, ACCENT, true));
        TextView note = label(getString(R.string.launcher_options_note), 12, 0x88FFFFFF, false);
        note.setPadding(0, dp(2), 0, dp(4));
        right.addView(note);
        ScrollView scroll = new ScrollView(this);
        optionsList = new LinearLayout(this);
        optionsList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(optionsList);
        right.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        return screen;
    }

    private void refresh() {
        boolean allowed = allowed();
        File root = gameRoot();
        checksList.removeAllViews();
        boolean exe = allowed && new File(root, "Speed.exe").isFile();
        addCheck("Speed.exe", exe);
        StringBuilder missing = new StringBuilder();
        for (String folder : new String[] {"GLOBAL", "TRACKS", "CARS", "FRONTEND", "LANGUAGES"})
            if (!(allowed && new File(root, folder).isDirectory())) missing.append(missing.length() == 0 ? "" : ", ").append(folder);
        addCheck(missing.length() == 0 ? getString(R.string.launcher_game_folders) : getString(R.string.launcher_folders_missing, missing), missing.length() == 0);
        // Without it the game has no text: JUGAR stays off, so say which file is missing.
        boolean language = allowed && !languages().isEmpty();
        if (exe && !language) addCheck(getString(R.string.launcher_language_missing), false);
        boolean ready = exe && language;
        status.setText(!allowed ? getString(R.string.launcher_storage_permission)
                : ready ? getString(R.string.launcher_storage_path) : getString(R.string.launcher_storage_copy));
        if (ready) {
            // The mods folder (GameMods): created with its instructions, its mods listed here.
            GameMods.prepare(this);
            List<String> mods = GameMods.names();
            if (!mods.isEmpty()) addCheck(GameOptions.get(this, GameOptions.MODS).equals("on")
                    ? getString(R.string.launcher_mods_list, String.join(", ", mods)) : getString(R.string.launcher_mods_disabled, mods.size()), true);
        }
        play.setEnabled(ready);
        play.setAlpha(ready ? 1f : .45f);
        access.setVisibility(allowed ? View.GONE : View.VISIBLE);
        refreshOptions();
    }

    private void refreshOptions() {
        optionsList.removeAllViews();
        GpuDrivers.Driver driver = GpuDrivers.selected(this);
        // Custom drivers (libadrenotools) exist only in the 64-bit build.
        if (android.os.Process.is64Bit())
            optionsList.addView(optionRow(getString(R.string.launcher_vulkan_driver), driver == null ? getString(R.string.launcher_system_default) : driver.name, this::chooseDriver));
        optionsList.addView(optionRow(getString(R.string.launcher_probe_driver), getString(R.string.launcher_probe_subtitle), () -> probeDriver(false)));
        optionsList.addView(optionRow(getString(R.string.launcher_app_language),
                getString(APP_LANGUAGE_LABELS[appLanguageIndex()]), this::chooseAppLanguage));
        optionsList.addView(optionRow(getString(R.string.launcher_game_language), gameLanguageLabel(), this::chooseGameLanguage));
        optionsList.addView(optionRow(getString(R.string.launcher_cache_reset), getString(R.string.launcher_cache_subtitle), () -> GraphicsCache.prompt(this)));
        for (GameOptions.Option option : GameOptions.ALL)
            optionsList.addView(optionRow(getString(option.title), option.label(this, GameOptions.get(this, option.key)), () -> chooseOption(option)));
        optionsList.addView(optionRow(getString(R.string.launcher_online_server), GameOptions.onlineServer(this), this::chooseOnlineServer));
        optionsList.addView(optionRow(getString(R.string.launcher_update_check),
                checkingUpdates ? getString(R.string.launcher_update_checking) : getString(R.string.launcher_version, ReleaseUpdates.installed(this)), () -> checkUpdates(true)));
        optionsList.addView(optionRow(getString(R.string.launcher_report_problem), getString(R.string.launcher_report_subtitle), () -> prepareReport(null)));
    }

    // ---- Options ---------------------------------------------------------------------------------------

    private int appLanguageIndex() {
        String current = AppLanguage.current(this);
        for (int i = 0; i < APP_LANGUAGES.length; i++) if (APP_LANGUAGES[i].equals(current)) return i;
        return 0;
    }

    private void chooseAppLanguage() {
        String[] names = new String[APP_LANGUAGE_LABELS.length];
        for (int i = 0; i < names.length; i++) names[i] = getString(APP_LANGUAGE_LABELS[i]);
        int checked = appLanguageIndex();
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.launcher_app_language)
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == checked) return;
                    if (AppLanguage.save(this, APP_LANGUAGES[which])) recreate();
                    else message(R.string.launcher_app_language, getString(R.string.launcher_app_language_save_error));
                }).setNegativeButton(R.string.launcher_cancel, null).show();
    }

    private List<GameLanguage> languages() {
        List<GameLanguage> found = new ArrayList<>();
        File root = gameRoot();
        for (GameLanguage language : GameLanguage.values())
            if (new File(root, "LANGUAGES/" + language.guestName + ".bin").isFile()) found.add(language);
        return found;
    }

    private String gameLanguageLabel() {
        String current = GameOptions.language(this);
        for (GameLanguage language : GameLanguage.values())
            if (language.guestName.equals(current)) return getString(language.label);
        return current;
    }

    private void chooseGameLanguage() {
        List<GameLanguage> found = allowed() ? languages() : new ArrayList<>();
        if (found.isEmpty()) {
            message(R.string.launcher_game_language, getString(R.string.launcher_game_language_empty));
            return;
        }
        String[] names = new String[found.size()];
        String current = GameOptions.language(this);
        int checked = -1;
        for (int i = 0; i < names.length; i++) {
            GameLanguage language = found.get(i);
            names[i] = getString(language.label);
            if (language.guestName.equals(current)) checked = i;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.launcher_game_language)
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    GameOptions.prefs(this).edit().putString(GameOptions.LANGUAGE, found.get(which).guestName).apply();
                    dialog.dismiss(); refreshOptions();
                }).setNegativeButton(R.string.launcher_cancel, null).show();
    }

    private void chooseOption(GameOptions.Option option) {
        String current = GameOptions.get(this, option.key);
        int checked = 0;
        for (int i = 0; i < option.values.length; i++) if (option.values[i].equals(current)) checked = i;
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(option.title)
                .setSingleChoiceItems(option.labels(this), checked, (dialog, which) -> {
                    GameOptions.set(this, option.key, option.values[which]);
                    dialog.dismiss(); refreshOptions();
                }).setNegativeButton(R.string.launcher_cancel, null).show();
    }

    private void chooseOnlineServer() {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setSingleLine(true);
        input.setText(GameOptions.onlineServer(this));
        input.setSelection(input.getText().length());
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(R.string.launcher_online_server)
                .setMessage(R.string.launcher_online_server_help)
                .setView(box)
                .setPositiveButton(R.string.launcher_save, (dialog, which) -> {
                    String value = input.getText().toString().trim();
                    if (!GameOptions.validServer(value)) { message(R.string.launcher_online_server, getString(R.string.launcher_online_server_invalid, value)); return; }
                    GameOptions.prefs(this).edit().putString(GameOptions.ONLINE_SERVER, value).apply();
                    refreshOptions();
                })
                .setNeutralButton(R.string.launcher_restore, (dialog, which) -> {
                    GameOptions.prefs(this).edit().remove(GameOptions.ONLINE_SERVER).apply();
                    refreshOptions();
                })
                .setNegativeButton(R.string.launcher_cancel, null).show();
    }

    /** Title of the driver dialog: this phone's GPU and the driver that suits it (GpuAdvice). */
    private android.view.View driverAdviceTitle() {
        String renderer = GpuAdvice.renderer(this);
        float density = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int padding = Math.round(22 * density);
        box.setPadding(padding, padding, padding, Math.round(6 * density));
        android.widget.TextView title = new android.widget.TextView(this);
        title.setText(R.string.launcher_vulkan_driver);
        title.setTextSize(20);
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        android.widget.TextView advice = new android.widget.TextView(this);
        advice.setText((renderer.isEmpty() ? "" : getString(R.string.launcher_gpu_line, renderer) + "\n") + GpuAdvice.advice(this, GpuAdvice.family(renderer)));
        advice.setTextSize(14);
        advice.setTextColor(0xCCFFFFFF);
        advice.setPadding(0, Math.round(8 * density), 0, 0);
        box.addView(title);
        box.addView(advice);
        return box;
    }

    private void chooseDriver() {
        List<GpuDrivers.Driver> drivers = GpuDrivers.list(this);
        String[] names = new String[drivers.size() + 1];
        names[0] = getString(R.string.launcher_system_driver);
        int selected = 0;
        for (int i = 0; i < drivers.size(); ++i) {
            names[i + 1] = drivers.get(i).name;
            if (drivers.get(i).id.equals(GpuDrivers.selectedId(this))) selected = i + 1;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setCustomTitle(driverAdviceTitle())
                .setSingleChoiceItems(names, selected, (dialog, which) -> {
                    GpuDrivers.select(this, which == 0 ? "" : drivers.get(which - 1).id);
                    refreshOptions(); dialog.dismiss();
                    String renderer = GpuAdvice.renderer(this);
                    if (which > 0 && GpuAdvice.mismatched(GpuAdvice.family(renderer), drivers.get(which - 1).name))
                        message(R.string.launcher_vulkan_driver, getString(R.string.launcher_driver_mismatch, renderer));
                })
                .setPositiveButton(R.string.launcher_import_zip, (dialog, which) -> startActivityForResult(
                        new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),
                        REQUEST_DRIVER_ZIP))
                .setNeutralButton(R.string.launcher_driver_remove, (dialog, which) -> {
                    GpuDrivers.Driver driver = GpuDrivers.selected(this);
                    if (driver == null) return;
                    try { GpuDrivers.remove(this, driver); refreshOptions(); }
                    catch (java.io.IOException error) { message(R.string.launcher_vulkan_driver, getString(R.string.launcher_driver_remove_error, errorDetail(error))); }
                })
                .setNegativeButton(R.string.launcher_back, null).show();
    }

    private void probeDriver(boolean thenPlay) {
        playAfterProbe = thenPlay;
        play.setEnabled(false);
        startActivityForResult(new Intent(this, GpuProbeActivity.class), REQUEST_DRIVER_PROBE);
    }

    private void showDriverReport(String report) {
        refresh();
        try {
            org.json.JSONObject gpu = new org.json.JSONObject(report);
            boolean failed = gpu.optBoolean("driverLoadFailed") || gpu.has("probeError");
            if (playAfterProbe && !failed && gpu.optBoolean("compatible")) { playAfterProbe = false; launch(); return; }
            // The player pressed PLAY: a driver that loads but lacks a feature the
            // probe checks may still run the game (issue #1107), so offer it.
            boolean wantedToPlay = playAfterProbe && !failed;
            playAfterProbe = false;
            String text = failed ? getString(R.string.launcher_probe_failure,
                    gpu.optString("probeError", getString(R.string.launcher_probe_init_error)))
                    : getString(R.string.launcher_gpu_line, gpu.optString("gpu"))
                      + "\n" + getString(R.string.launcher_probe_vulkan, gpu.optString("vulkan"))
                      + "\n" + getString(R.string.launcher_probe_driver_info, gpu.optString("driverName", "—"), gpu.optString("driverInfo"))
                      + "\n" + getString(R.string.launcher_probe_bc_textures, getString(gpu.optBoolean("bcTextures")
                              ? R.string.launcher_probe_texture_gpu : R.string.launcher_probe_texture_cpu))
                      + (gpu.optString("vertexFormatsMissing").isEmpty() ? ""
                              : "\n" + getString(R.string.launcher_probe_vertex_missing, gpu.optString("vertexFormatsMissing")))
                      + "\n" + (gpu.optBoolean("compatible") ? getString(R.string.launcher_probe_compatible)
                              : getString(R.string.launcher_probe_features_missing, gpu.optJSONArray("missing")));
            showDriverResult(text, wantedToPlay);
        } catch (Exception error) {
            playAfterProbe = false;
            message(R.string.launcher_probe_title, getString(R.string.launcher_probe_invalid, errorDetail(error)));
        }
    }

    private void showDriverResult(String text, boolean wantedToPlay) {
        AlertDialog.Builder dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.launcher_probe_title).setMessage(text).setPositiveButton(R.string.launcher_ok, null)
                .setNeutralButton(R.string.launcher_probe_use_system, (d, which) -> {
                    GpuDrivers.select(this, ""); refreshOptions();
                });
        if (wantedToPlay) dialog.setNegativeButton(R.string.launcher_play_anyway, (d, which) -> launch());
        dialog.show();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_DRIVER_PROBE) {
            if (resultCode == RESULT_OK && data != null && data.getStringExtra("gpu_report") != null) {
                showDriverReport(data.getStringExtra("gpu_report"));
            } else {
                playAfterProbe = false;
                refresh();
                showDriverResult(getString(R.string.launcher_probe_failure, getString(R.string.launcher_probe_cancelled)), false);
            }
        } else if (requestCode == REQUEST_DRIVER_ZIP && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri zip = data.getData();
            status.setText(R.string.launcher_driver_importing);
            worker.execute(() -> {
                try {
                    GpuDrivers.Driver driver = GpuDrivers.importZip(this, zip);
                    main.post(() -> {
                        GpuDrivers.select(this, driver.id);
                        if (isFinishing() || isDestroyed()) return;
                        refresh();
                        status.setText(getString(R.string.launcher_driver_imported, driver.name));
                    });
                } catch (Exception error) {
                    main.post(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        refresh();
                        message(R.string.launcher_vulkan_driver, getString(R.string.launcher_driver_import_error, errorDetail(error)));
                    });
                }
            });
        }
    }

    // ---- Updates and reports ---------------------------------------------------------------------------

    private void checkUpdates(boolean manual) {
        if (checkingUpdates) return;
        checkingUpdates = true;
        if (optionsList != null) refreshOptions();
        ReleaseUpdates.check(this, manual, result -> {
            checkingUpdates = false;
            if (isFinishing() || isDestroyed()) return;
            refreshOptions();
            if (result.error != null) { if (manual) message(R.string.launcher_updates, result.error); return; }
            if (!ReleaseVersion.newer(result.tag, ReleaseUpdates.installed(this))) {
                if (manual) message(R.string.launcher_updates, getString(R.string.launcher_update_current, ReleaseUpdates.installed(this)));
                return;
            }
            android.content.SharedPreferences updates = ReleaseUpdates.prefs(this);
            if (!manual && result.tag.equals(updates.getString("notified_tag", ""))) return;
            updates.edit().putString("notified_tag", result.tag).apply();
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(getString(R.string.launcher_update_available, result.tag))
                    .setMessage(R.string.launcher_update_instructions)
                    .setPositiveButton(R.string.launcher_update_install, (dialog, which) -> openUrl(Uri.parse(result.url)))
                    .setNegativeButton(R.string.launcher_later, null).show();
        });
    }

    /**
     * Builds the report ZIP, saves it to Download/NFSU1 and opens a pre-filled GitHub issue. GitHub
     * cannot take an attachment through the link, so the issue already carries a technical summary
     * and the player is told where the ZIP is to attach it.
     */
    private void prepareReport(String crash) {
        status.setText(R.string.launcher_report_preparing);
        worker.execute(() -> {
            try {
                File report = Diagnostics.createReport(this);
                String location = Diagnostics.saveToDownloads(this, report);
                Uri issue = Diagnostics.issueUri(this, crash, location);
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    refresh();
                    new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle(R.string.launcher_report_github)
                            .setMessage(getString(R.string.launcher_report_saved, location))
                            .setPositiveButton(R.string.launcher_github_open, (dialog, which) -> openUrl(issue))
                            .setNegativeButton(R.string.launcher_cancel, null).show();
                });
            } catch (Exception error) {
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    refresh();
                    message(R.string.launcher_report_problem, getString(R.string.launcher_report_failed, errorDetail(error)));
                });
            }
        });
    }

    private void openUrl(Uri uri) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); }
        catch (android.content.ActivityNotFoundException error) { message(R.string.launcher_link_title, getString(R.string.launcher_browser_missing, uri)); }
    }

    // ---- Launch ----------------------------------------------------------------------------------------

    private void play() {
        if (suggest64BitApk()) return;
        if (warnUnsupportedMods()) return;
        if (suggestLighterSettings()) return;
        if (android.os.Process.is64Bit() && GpuDrivers.selected(this) != null) probeDriver(true);
        else launch();
    }

    // SoCs whose GPU cannot run the game at 75-100% resolution: PowerVR BXM/GE83xx,
    // Mali-G52/G57 MC1-2, Adreno 610/613/619. Moto g54 reports (MT6855) showed lag and
    // audio cuts at native resolution. Asked once; the options stay the player's.
    private static final String[] WEAK_GPU_SOCS = {"MT6855", "MT6765", "MT6762", "MT6768", "MT6769", "MT6785",
            "MT6789", "MT6833", "MT6835", "T606", "T612", "T616", "T618", "UMS9230", "SC9863", "SM6225", "SM4350",
            "SM4450", "SM6115"};

    // A 64-bit phone running the 32-bit APK: slower code and no Turnip/PanVK drivers.
    // About 40 reports in two weeks came from such phones (Dimensity 7050, Helio G85/G99,
    // Snapdragon 4 Gen 2). The arm64 APK installs over this one and keeps the saves.
    // Asked once.
    // .asi/.dll/.exe files in the mods folder cannot run: the game is the lifted original
    // executable. Said once for each set of such files.
    private boolean warnUnsupportedMods() {
        if (!GameOptions.get(this, GameOptions.MODS).equals("on")) return false;
        List<String> code = GameMods.unsupported();
        String key = String.join("|", code);
        if (code.isEmpty() || key.equals(GameOptions.prefs(this).getString("mods_unsupported_shown", ""))) return false;
        GameOptions.prefs(this).edit().putString("mods_unsupported_shown", key).apply();
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.launcher_mods_unsupported)
                .setMessage(getString(R.string.launcher_mods_unsupported_message, String.join("\n", code)))
                .setPositiveButton(R.string.launcher_play_as_is, (dialog, which) -> play())
                .show();
        return true;
    }

    private boolean suggest64BitApk() {
        if (android.os.Process.is64Bit() || Build.SUPPORTED_64_BIT_ABIS.length == 0
                || GameOptions.prefs(this).getBoolean("abi_asked", false)) return false;
        GameOptions.prefs(this).edit().putBoolean("abi_asked", true).apply();
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.launcher_abi_title)
                .setMessage(R.string.launcher_abi_message)
                .setPositiveButton(R.string.launcher_abi_download, (dialog, which) -> openUrl(Uri.parse(ReleaseUpdates.LATEST_PAGE)))
                .setNegativeButton(R.string.launcher_play_as_is, (dialog, which) -> play())
                .show();
        return true;
    }

    private boolean suggestLighterSettings() {
        if (Build.VERSION.SDK_INT < 31 || GameOptions.prefs(this).getBoolean("light_settings_asked", false)) return false;
        String soc = Build.SOC_MODEL == null ? "" : Build.SOC_MODEL.toUpperCase(java.util.Locale.ROOT);
        boolean weak = false;
        for (String model : WEAK_GPU_SOCS) if (soc.contains(model)) weak = true;
        String resolution = GameOptions.get(this, GameOptions.RESOLUTION);
        if (!weak || !(resolution.equals("100") || resolution.equals("75"))) return false;
        GameOptions.prefs(this).edit().putBoolean("light_settings_asked", true).apply();
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.launcher_light_title)
                .setMessage(getString(R.string.launcher_light_message))
                .setPositiveButton(R.string.launcher_light_apply, (dialog, which) -> {
                    GameOptions.prefs(this).edit().putString(GameOptions.RESOLUTION, "50").apply();
                    refreshOptions();
                    play();
                })
                .setNegativeButton(R.string.launcher_play_as_is, (dialog, which) -> play())
                .show();
        return true;
    }

    private void launch() {
        // Each launch uses a fresh guest machine in the dedicated :game process.
        android.app.ActivityManager manager = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
        List<android.app.ActivityManager.RunningAppProcessInfo> processes = manager.getRunningAppProcesses();
        if (processes != null) for (android.app.ActivityManager.RunningAppProcessInfo process : processes)
            if (process.uid == android.os.Process.myUid() && process.processName.equals(getPackageName() + ":game"))
                android.os.Process.killProcess(process.pid);
        DisplayMetrics metrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(metrics);
        int[] size = GameOptions.renderSize(this, Math.max(metrics.widthPixels, metrics.heightPixels),
                Math.min(metrics.widthPixels, metrics.heightPixels));
        String[] loader = GpuDrivers.loaderArguments(this);
        startActivity(new Intent(this, GameActivity.class)
                .putExtra("language", GameOptions.language(this))
                .putExtra("renderWidth", size[0]).putExtra("renderHeight", size[1])
                .putExtra("frameCap", Integer.parseInt(GameOptions.get(this, GameOptions.FPS)))
                .putExtra("widescreen", GameOptions.get(this, GameOptions.WIDESCREEN).equals("on"))
                .putExtra("mods", GameOptions.get(this, GameOptions.MODS).equals("on"))
                .putExtra("minimapTop", GameOptions.get(this, GameOptions.MINIMAP).equals("top"))
                .putExtra("backBuffers", Integer.parseInt(GameOptions.get(this, GameOptions.LATENCY)))
                .putExtra("cpuTextures", GameOptions.get(this, GameOptions.TEXTURES).equals("cpu"))
                .putExtra("padJoystick", GameOptions.get(this, GameOptions.GAMEPAD).equals("directinput"))
                .putExtra("onlineServer", GameOptions.onlineServer(this))
                .putExtra("driverLoader", loader));
    }

    // ---- Storage ---------------------------------------------------------------------------------------

    private static File gameRoot() { return new File(Environment.getExternalStorageDirectory(), "nfsu1"); }

    private boolean allowed() {
        return Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager()
            : checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestAccess() {
        if (Build.VERSION.SDK_INT >= 30)
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
        else requestPermissions(new String[] {Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        refresh();
    }

    @Override protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }

    // ---- Widgets ---------------------------------------------------------------------------------------

    private void addCheck(String name, boolean ok) {
        TextView row = label((ok ? "✓  " : "✗  ") + name, 13, ok ? 0xFF7CD992 : 0xFFFF6B6B, false);
        row.setPadding(0, dp(2), 0, dp(2));
        checksList.addView(row);
    }

    private View optionRow(String title, String value, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x16FF7A1A);
        bg.setCornerRadius(dp(10));
        row.setBackground(bg);
        row.setClickable(true);
        row.setOnClickListener(v -> onClick.run());
        row.addView(label(title, 14, Color.WHITE, false), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView current = label(value + "  ›", 13, ACCENT, true);
        current.setGravity(Gravity.END);
        row.addView(current, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(5);
        row.setLayoutParams(lp);
        return row;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC1C0D08);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), 0x44FF7A1A);
        card.setBackground(bg);
        return card;
    }

    // The ports' official developer channel.
    static final String CHANNEL = "https://www.youtube.com/@daniel54bhp";
    private void openChannel() {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(CHANNEL))); }
        catch (android.content.ActivityNotFoundException e) { message(R.string.launcher_link_title, getString(R.string.launcher_browser_missing, CHANNEL)); }
    }

    private Button actionButton(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(primary ? 0xFF1F0802 : Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, primary ? 22 : 15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setLetterSpacing(primary ? .12f : 0f);
        GradientDrawable bg = primary
                ? new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xFFFFB13D, 0xFFE3261B})
                : new GradientDrawable();
        if (!primary) { bg.setColor(0x22FFFFFF); bg.setStroke(dp(1), 0x55FFFFFF); }
        bg.setCornerRadius(dp(14));
        b.setBackground(bg);
        b.setStateListAnimator(null);
        return b;
    }

    private TextView label(String text, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) { t.setTypeface(Typeface.DEFAULT_BOLD); t.setLetterSpacing(.06f); }
        return t;
    }

    private static String errorDetail(Exception error) {
        String detail = error.getLocalizedMessage();
        return detail != null ? detail : error.getClass().getSimpleName();
    }

    private void message(int title, String text) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title).setMessage(text).setPositiveButton(R.string.launcher_ok, null).show();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}

package com.herabarman.anuai.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.example.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.slider.Slider;
import com.herabarman.anuai.ai.llm.LocalLlmEngine;
import com.herabarman.anuai.ai.llm.OfflineModelManager;
import com.herabarman.anuai.automation.accessibility.AnuAccessibilityService;
import com.herabarman.anuai.core.bus.AnuEventBus;
import com.herabarman.anuai.core.config.AnuSettingsPrefs;
import com.herabarman.anuai.core.config.AppConstants;
import com.herabarman.anuai.service.AnuAssistantService;
import com.herabarman.anuai.service.AnuNotificationListenerService;
import com.herabarman.anuai.service.FloatingOrbService;
import com.herabarman.anuai.voice.tts.FemaleVoiceManager;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SettingsActivity extends AppCompatActivity {

    private FemaleVoiceManager voiceManager;
    private final OfflineModelManager modelManager = new OfflineModelManager();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private boolean suppressListeners = false;

    private ChipGroup chipGroupLang;
    private MaterialSwitch switchAutoSpeak;
    private MaterialSwitch switchBackgroundVoice;
    private MaterialSwitch switchFloatingOrb;
    private MaterialSwitch switchBossMood;
    private MaterialSwitch switchVisionMouse;
    private MaterialSwitch switchEyeGesture;
    private MaterialSwitch switchHandGesture;
    private Slider sliderPitch;
    private Slider sliderRate;
    private TextView tvPitchLabel;
    private TextView tvRateLabel;
    private TextView tvActiveBnVoice;
    private TextView tvActiveEnVoice;
    private TextView badgeAccessibility;
    private TextView badgeNotif;
    private TextView badgeRuntime;
    private TextView badgeWriteSettings;
    private TextView tvModelStatus;
    private MaterialButton btnDeleteModel;
    private LinearLayout layoutDownloadProgress;
    private TextView tvDownloadTitle;
    private LinearProgressIndicator progressDownload;
    private TextView tvDownloadStats;
    private LinearLayout containerModelCatalog;

    private final ActivityResultLauncher<String[]> modelPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    Toast.makeText(this, "মডেল লোড হচ্ছে...", Toast.LENGTH_SHORT).show();
                    executor.execute(() -> {
                        LocalLlmEngine llm = new LocalLlmEngine();
                        boolean ok = llm.importModelFromUri(this, uri);
                        runOnUiThread(() -> {
                            refreshAllStatus();
                            Toast.makeText(this,
                                    ok ? "অফলাইন মডেল সফলভাবে যুক্ত হয়েছে!" : "মডেল লোড করা যায়নি (.task ফাইল দিন)",
                                    Toast.LENGTH_LONG).show();
                        });
                    });
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        applySafeInsets();
        voiceManager = new FemaleVoiceManager(this);

        initViews();
        bindListeners();
        renderModelCatalog();
        refreshAllStatus();
    }

    private void applySafeInsets() {
        View root = findViewById(R.id.settingsRoot);
        View topBar = findViewById(R.id.settingsTopBar);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            topBar.setPadding(
                    topBar.getPaddingLeft(),
                    sys.top + dp(10),
                    topBar.getPaddingRight(),
                    topBar.getPaddingBottom()
            );
            v.setPadding(sys.left, 0, sys.right, sys.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void initViews() {
        chipGroupLang = findViewById(R.id.chipGroupLang);
        switchAutoSpeak = findViewById(R.id.switchAutoSpeak);
        switchBackgroundVoice = findViewById(R.id.switchBackgroundVoice);
        switchFloatingOrb = findViewById(R.id.switchFloatingOrb);
        switchBossMood = findViewById(R.id.switchBossMood);
        switchVisionMouse = findViewById(R.id.switchVisionMouse);
        switchEyeGesture = findViewById(R.id.switchEyeGesture);
        switchHandGesture = findViewById(R.id.switchHandGesture);
        sliderPitch = findViewById(R.id.sliderPitch);
        sliderRate = findViewById(R.id.sliderRate);
        tvPitchLabel = findViewById(R.id.tvPitchLabel);
        tvRateLabel = findViewById(R.id.tvRateLabel);
        tvActiveBnVoice = findViewById(R.id.tvActiveBnVoice);
        tvActiveEnVoice = findViewById(R.id.tvActiveEnVoice);
        badgeAccessibility = findViewById(R.id.badgeAccessibility);
        badgeNotif = findViewById(R.id.badgeNotif);
        badgeRuntime = findViewById(R.id.badgeRuntime);
        badgeWriteSettings = findViewById(R.id.badgeWriteSettings);
        tvModelStatus = findViewById(R.id.tvModelStatus);
        btnDeleteModel = findViewById(R.id.btnDeleteModel);
        layoutDownloadProgress = findViewById(R.id.layoutDownloadProgress);
        tvDownloadTitle = findViewById(R.id.tvDownloadTitle);
        progressDownload = findViewById(R.id.progressDownload);
        tvDownloadStats = findViewById(R.id.tvDownloadStats);
        containerModelCatalog = findViewById(R.id.containerModelCatalog);
    }

    private void bindListeners() {
        findViewById(R.id.btnSettingsBack).setOnClickListener(v -> finish());

        chipGroupLang.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (suppressListeners || checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chipLangEn) {
                AnuSettingsPrefs.setLanguageMode(this, AnuSettingsPrefs.LANG_EN);
            } else if (id == R.id.chipLangBn) {
                AnuSettingsPrefs.setLanguageMode(this, AnuSettingsPrefs.LANG_BN);
            } else {
                AnuSettingsPrefs.setLanguageMode(this, AnuSettingsPrefs.LANG_AUTO);
            }
            renderModelCatalog();
            AnuEventBus.postSettingsUpdated();
        });

        switchAutoSpeak.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressListeners) return;
            AnuSettingsPrefs.setAutoSpeakEnabled(this, isChecked);
            AnuEventBus.postSettingsUpdated();
        });

        findViewById(R.id.rowPickBnVoice).setOnClickListener(v -> showVoicePickerDialog(true));
        findViewById(R.id.rowPickEnVoice).setOnClickListener(v -> showVoicePickerDialog(false));

        sliderPitch.addOnChangeListener((slider, value, fromUser) -> {
            updatePitchLabel(value);
            if (fromUser) {
                AnuSettingsPrefs.setTtsPitch(this, value);
                voiceManager.refreshCachedVoices();
                AnuEventBus.postSettingsUpdated();
            }
        });

        sliderRate.addOnChangeListener((slider, value, fromUser) -> {
            updateRateLabel(value);
            if (fromUser) {
                AnuSettingsPrefs.setTtsRate(this, value);
                voiceManager.refreshCachedVoices();
                AnuEventBus.postSettingsUpdated();
            }
        });

        findViewById(R.id.btnTestBnVoice).setOnClickListener(v ->
                voiceManager.speakForce("হ্যালো, আমি অণু! এখন কি আমার কণ্ঠ একদম স্বাভাবিক আর মিষ্টি লাগছে?"));

        findViewById(R.id.btnTestEnVoice).setOnClickListener(v ->
                voiceManager.speakForce("Hello, I am Anu. How does my voice sound now?"));

        findViewById(R.id.btnSystemTtsSettings).setOnClickListener(v -> {
            try {
                startActivity(new Intent("com.android.settings.TTS_SETTINGS"));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });

        switchBackgroundVoice.setOnCheckedChangeListener((btn, checked) -> {
            if (suppressListeners) return;
            if (checked && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                suppressListeners = true;
                btn.setChecked(false);
                suppressListeners = false;
                requestRuntimePermissions();
                return;
            }
            Intent svc = new Intent(this, AnuAssistantService.class);
            if (checked) {
                ContextCompat.startForegroundService(this, svc);
            } else {
                stopService(svc);
            }
            btn.postDelayed(this::refreshAllStatus, 350);
        });

        switchFloatingOrb.setOnCheckedChangeListener((btn, checked) -> {
            if (suppressListeners) return;
            if (checked && !Settings.canDrawOverlays(this)) {
                suppressListeners = true;
                btn.setChecked(false);
                suppressListeners = false;
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(intent);
                Toast.makeText(this, "ফ্লোটিং বাবল দেখাতে Display over other apps চালু করুন", Toast.LENGTH_LONG).show();
                return;
            }
            Intent svc = new Intent(this, FloatingOrbService.class);
            if (checked) {
                startService(svc);
            } else {
                stopService(svc);
            }
            btn.postDelayed(this::refreshAllStatus, 350);
        });

        switchBossMood.setOnCheckedChangeListener((btn, checked) -> {
            if (suppressListeners) return;
            AnuSettingsPrefs.setRomanticBossMode(this, checked);
            AnuEventBus.postSettingsUpdated();
        });

        switchVisionMouse.setOnCheckedChangeListener((btn, checked) -> {
            if (suppressListeners) return;
            if (checked) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                        != PackageManager.PERMISSION_GRANTED) {
                    suppressListeners = true;
                    btn.setChecked(false);
                    suppressListeners = false;
                    requestRuntimePermissions();
                    Toast.makeText(this, "চোখ ও হাতের ইশারা বুঝতে Camera পারমিশন দিন", Toast.LENGTH_LONG).show();
                    return;
                }
                if (!Settings.canDrawOverlays(this)) {
                    suppressListeners = true;
                    btn.setChecked(false);
                    suppressListeners = false;
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                    Toast.makeText(this, "মাউস কার্সর দেখাতে Display over other apps চালু করুন", Toast.LENGTH_LONG).show();
                    return;
                }
                if (!AnuAccessibilityService.isConnected()) {
                    Toast.makeText(this, "ক্লিক ও স্ক্রল কাজ করতে Accessibility চালু রাখুন", Toast.LENGTH_LONG).show();
                }
                ContextCompat.startForegroundService(this,
                        new Intent(this, com.herabarman.anuai.vision.AnuVisionCursorService.class));
            } else {
                stopService(new Intent(this, com.herabarman.anuai.vision.AnuVisionCursorService.class));
            }
            btn.postDelayed(this::refreshAllStatus, 400);
        });

        switchEyeGesture.setOnCheckedChangeListener((btn, checked) -> {
            if (suppressListeners) return;
            AnuSettingsPrefs.setEyeGestureEnabled(this, checked);
        });

        switchHandGesture.setOnCheckedChangeListener((btn, checked) -> {
            if (suppressListeners) return;
            AnuSettingsPrefs.setHandGestureEnabled(this, checked);
        });

        findViewById(R.id.btnDeveloperContact).setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.facebook.com/luckyhera0")));
            } catch (Exception e) {
                Toast.makeText(this, "https://www.facebook.com/luckyhera0", Toast.LENGTH_LONG).show();
            }
        });

        findViewById(R.id.rowPermAccessibility).setOnClickListener(v -> {
            if (AnuAccessibilityService.isAccessibilitySettingEnabled(this) && !AnuAccessibilityService.isConnected()) {
                Toast.makeText(this, "সিস্টেম সার্ভিস বন্ধ করেছে—অনুগ্রহ করে আনু কন্ট্রোল অফ করে আবার অন করুন।", Toast.LENGTH_LONG).show();
            }
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });

        findViewById(R.id.rowPermNotif).setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));

        findViewById(R.id.rowPermRuntime).setOnClickListener(v -> requestRuntimePermissions());

        findViewById(R.id.rowPermWriteSettings).setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        });

        btnDeleteModel.setOnClickListener(v -> {
            File activeFile = OfflineModelManager.getActiveModelFile(this);
            if (activeFile == null) return;
            new MaterialAlertDialogBuilder(this)
                    .setTitle("সক্রিয় মডেল মুছবেন?")
                    .setMessage("শুধুমাত্র বর্তমান সক্রিয় .task মডেলটি মুছে ফেলা হবে। অন্য সেভ করা মডেলগুলো নিরাপদ থাকবে।")
                    .setPositiveButton("মুছুন", (d, w) -> {
                        OfflineModelManager.deleteSavedModel(this, activeFile);
                        renderModelCatalog();
                        refreshAllStatus();
                        Toast.makeText(this, "মডেল মুছে ফেলা হয়েছে।", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("বাতিল", null)
                    .show();
        });

        findViewById(R.id.btnCancelDownload).setOnClickListener(v -> {
            modelManager.cancelDownload();
            tvDownloadStats.setText("বাতিল করা হচ্ছে...");
        });

        findViewById(R.id.btnDownloadCustomUrl).setOnClickListener(v -> showCustomUrlDialog());

        findViewById(R.id.btnImportModel).setOnClickListener(v ->
                modelPickerLauncher.launch(new String[]{"*/*"}));

        findViewById(R.id.btnClearChat).setOnClickListener(v -> {
            AnuEventBus.postClearChatRequested();
            Toast.makeText(this, "চ্যাট হিস্ট্রি পরিষ্কার হয়েছে।", Toast.LENGTH_SHORT).show();
        });
    }

    private void renderModelCatalog() {
        containerModelCatalog.removeAllViews();
        boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
        File activeFile = OfflineModelManager.getActiveModelFile(this);
        String activePath = activeFile != null ? activeFile.getAbsolutePath() : "";

        for (OfflineModelManager.ModelCatalogItem item : OfflineModelManager.getCatalog()) {
            File itemFile = OfflineModelManager.getModelFileForCatalogId(this, item.id);
            boolean isDownloaded = itemFile.exists() && itemFile.length() > 1024 * 1024;
            boolean isThisActive = isDownloaded && itemFile.getAbsolutePath().equals(activePath);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(isThisActive ? R.drawable.bg_chip_active : R.drawable.bg_chip_glass);
            row.setPadding(dp(12), dp(10), dp(10), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = dp(8);
            row.setLayoutParams(lp);

            LinearLayout infoCol = new LinearLayout(this);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            String savedSize = isDownloaded
                    ? String.format(Locale.US, "%d MB সেভ আছে", itemFile.length() / (1024 * 1024))
                    : item.sizeLabel;
            TextView title = new TextView(this);
            title.setText(item.title + " • " + savedSize);
            title.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            title.setTextSize(13f);

            TextView sub = new TextView(this);
            sub.setText(en ? item.subtitleEn : item.subtitleBn);
            sub.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            sub.setTextSize(11f);
            sub.setPadding(0, dp(2), dp(8), 0);

            infoCol.addView(title);
            infoCol.addView(sub);

            MaterialButton actionBtn = new MaterialButton(this);
            actionBtn.setCornerRadius(dp(12));
            actionBtn.setMinimumHeight(dp(48));
            actionBtn.setTextSize(12f);

            if (isThisActive) {
                actionBtn.setText(en ? "Active ✓" : "চালু ✓");
                actionBtn.setEnabled(false);
            } else if (isDownloaded) {
                actionBtn.setText(en ? "Use" : "চালু করুন");
                actionBtn.setEnabled(!modelManager.isDownloading());
                actionBtn.setOnClickListener(v -> activateSavedModelAsync(itemFile, item.title));
            } else {
                actionBtn.setText(en ? "Download" : "ডাউনলোড");
                actionBtn.setEnabled(!modelManager.isDownloading());
                actionBtn.setOnClickListener(v -> beginCatalogDownload(item));
            }

            row.addView(infoCol);
            row.addView(actionBtn);

            if (isDownloaded) {
                android.widget.ImageButton delBtn = new android.widget.ImageButton(this);
                delBtn.setImageResource(R.drawable.ic_trash);
                delBtn.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                delBtn.setContentDescription("মডেল মুছুন");
                delBtn.setMinimumWidth(dp(48));
                delBtn.setMinimumHeight(dp(48));
                delBtn.setOnClickListener(v -> confirmDeleteSingleModel(itemFile, item.title));
                row.addView(delBtn);
            }

            containerModelCatalog.addView(row);
        }

        List<OfflineModelManager.SavedModelInfo> extras = OfflineModelManager.listExtraSavedModels(this);
        for (OfflineModelManager.SavedModelInfo extra : extras) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(extra.isActive ? R.drawable.bg_chip_active : R.drawable.bg_chip_glass);
            row.setPadding(dp(12), dp(10), dp(10), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = dp(8);
            row.setLayoutParams(lp);

            LinearLayout infoCol = new LinearLayout(this);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView title = new TextView(this);
            title.setText(extra.displayName + " • " + (extra.sizeBytes / (1024 * 1024)) + " MB");
            title.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            title.setTextSize(13f);

            TextView sub = new TextView(this);
            sub.setText(en ? "Saved local .task model" : "ফোনে সেভ করা .task মডেল");
            sub.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            sub.setTextSize(11f);
            infoCol.addView(title);
            infoCol.addView(sub);

            MaterialButton actionBtn = new MaterialButton(this);
            actionBtn.setCornerRadius(dp(12));
            actionBtn.setMinimumHeight(dp(48));
            actionBtn.setTextSize(12f);
            if (extra.isActive) {
                actionBtn.setText(en ? "Active ✓" : "চালু ✓");
                actionBtn.setEnabled(false);
            } else {
                actionBtn.setText(en ? "Use" : "চালু করুন");
                actionBtn.setOnClickListener(v -> activateSavedModelAsync(extra.file, extra.displayName));
            }

            android.widget.ImageButton delBtn = new android.widget.ImageButton(this);
            delBtn.setImageResource(R.drawable.ic_trash);
            delBtn.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            delBtn.setContentDescription("মডেল মুছুন");
            delBtn.setMinimumWidth(dp(48));
            delBtn.setMinimumHeight(dp(48));
            delBtn.setOnClickListener(v -> confirmDeleteSingleModel(extra.file, extra.displayName));

            row.addView(infoCol);
            row.addView(actionBtn);
            row.addView(delBtn);
            containerModelCatalog.addView(row);
        }
    }

    private void activateSavedModelAsync(File modelFile, String title) {
        Toast.makeText(this, title + " চালু হচ্ছে...", Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            boolean ok = OfflineModelManager.activateSavedModel(this, modelFile, title);
            runOnUiThread(() -> {
                renderModelCatalog();
                refreshAllStatus();
                if (ok) {
                    Toast.makeText(this, title + " চালু হয়েছে! আগের মডেল সেভই থাকলো।", Toast.LENGTH_SHORT).show();
                } else {
                    String err = LocalLlmEngine.getLastLoadError();
                    Toast.makeText(this, "মডেল লোড হয়নি" + (err.isEmpty() ? "" : ": " + err), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void confirmDeleteSingleModel(File file, String title) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title + " মুছবেন?")
                .setMessage("শুধুমাত্র এই .task ফাইলটি মুছে ফেলা হবে।")
                .setPositiveButton("মুছুন", (d, w) -> {
                    OfflineModelManager.deleteSavedModel(this, file);
                    renderModelCatalog();
                    refreshAllStatus();
                    Toast.makeText(this, "মডেল মুছে ফেলা হয়েছে।", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("বাতিল", null)
                .show();
    }

    private void beginCatalogDownload(OfflineModelManager.ModelCatalogItem item) {
        if (modelManager.isDownloading()) {
            Toast.makeText(this, "একটি ডাউনলোড চলছে, অনুগ্রহ করে অপেক্ষা করুন।", Toast.LENGTH_SHORT).show();
            return;
        }
        layoutDownloadProgress.setVisibility(View.VISIBLE);
        tvDownloadTitle.setText(item.title + " ডাউনলোড হচ্ছে...");
        progressDownload.setIndeterminate(true);
        tvDownloadStats.setText("সার্ভারের সাথে সংযোগ হচ্ছে...");
        renderModelCatalog();

        modelManager.startDownload(this, item, createDownloadCallback());
    }

    private void showCustomUrlDialog() {
        final EditText etUrl = new EditText(this);
        etUrl.setHint("https://.../model.task");
        etUrl.setSingleLine(true);
        int pad = dp(18);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(pad, dp(8), pad, 0);
        box.addView(etUrl, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        new MaterialAlertDialogBuilder(this)
                .setTitle("সরাসরি .task লিংক দিন")
                .setMessage("যেকোনো সরাসরি .task ফাইলের ডাউনলোড URL বসিয়ে দিন:")
                .setView(box)
                .setPositiveButton("ডাউনলোড", (d, w) -> {
                    String url = etUrl.getText().toString().trim();
                    if (!url.isEmpty()) {
                        layoutDownloadProgress.setVisibility(View.VISIBLE);
                        tvDownloadTitle.setText("কাস্টম মডেল ডাউনলোড হচ্ছে...");
                        progressDownload.setIndeterminate(true);
                        tvDownloadStats.setText("সংযোগ হচ্ছে...");
                        modelManager.startCustomUrlDownload(this, url, createDownloadCallback());
                    }
                })
                .setNegativeButton("বাতিল", null)
                .show();
    }

    private OfflineModelManager.DownloadCallback createDownloadCallback() {
        return new OfflineModelManager.DownloadCallback() {
            @Override
            public void onProgress(long downloadedBytes, long totalBytes, int percent) {
                double dMb = downloadedBytes / (1024.0 * 1024.0);
                if (totalBytes > 0 && percent >= 0) {
                    double tMb = totalBytes / (1024.0 * 1024.0);
                    progressDownload.setIndeterminate(false);
                    progressDownload.setProgress(percent);
                    tvDownloadStats.setText(String.format(Locale.US, "%.1f MB / %.1f MB (%d%%)", dMb, tMb, percent));
                } else {
                    progressDownload.setIndeterminate(true);
                    tvDownloadStats.setText(String.format(Locale.US, "%.1f MB ডাউনলোড হয়েছে...", dMb));
                }
            }

            @Override
            public void onSuccess(String modelTitle) {
                layoutDownloadProgress.setVisibility(View.GONE);
                renderModelCatalog();
                refreshAllStatus();
                Toast.makeText(SettingsActivity.this,
                        modelTitle + " ডাউনলোড ও চালু হয়েছে!", Toast.LENGTH_LONG).show();
            }

            @Override
            public void onError(String message) {
                layoutDownloadProgress.setVisibility(View.GONE);
                renderModelCatalog();
                Toast.makeText(SettingsActivity.this, message, Toast.LENGTH_LONG).show();
            }

            @Override
            public void onCancelled() {
                layoutDownloadProgress.setVisibility(View.GONE);
                renderModelCatalog();
                Toast.makeText(SettingsActivity.this, "ডাউনলোড বাতিল করা হয়েছে।", Toast.LENGTH_SHORT).show();
            }
        };
    }

    private void showVoicePickerDialog(boolean bangla) {
        if (!voiceManager.isReady()) {
            Toast.makeText(this, "ভয়েস ইঞ্জিন প্রস্তুত হচ্ছে, একটু পর চেষ্টা করুন।", Toast.LENGTH_SHORT).show();
            return;
        }
        List<FemaleVoiceManager.VoiceOption> options = voiceManager.getAvailableVoices(bangla);
        List<String> labels = new ArrayList<>();
        List<String> voiceNames = new ArrayList<>();
        labels.add(bangla ? "Auto (সেরা মেয়ের কণ্ঠ)" : "Auto (Best Female Voice)");
        voiceNames.add("");

        for (FemaleVoiceManager.VoiceOption opt : options) {
            labels.add(opt.displayLabel);
            voiceNames.add(opt.name);
        }

        String current = bangla
                ? AnuSettingsPrefs.getSelectedBanglaVoice(this)
                : AnuSettingsPrefs.getSelectedEnglishVoice(this);
        int checkedIdx = Math.max(0, voiceNames.indexOf(current));

        new MaterialAlertDialogBuilder(this)
                .setTitle(bangla ? "বাংলা মেয়ের কণ্ঠ নির্বাচন" : "Select English Female Voice")
                .setSingleChoiceItems(labels.toArray(new String[0]), checkedIdx, (dialog, which) -> {
                    String picked = voiceNames.get(which);
                    if (bangla) {
                        AnuSettingsPrefs.setSelectedBanglaVoice(this, picked);
                    } else {
                        AnuSettingsPrefs.setSelectedEnglishVoice(this, picked);
                    }
                    voiceManager.refreshCachedVoices();
                    AnuEventBus.postSettingsUpdated();
                    refreshVoiceLabelsDelayed();
                    voiceManager.speakForce(bangla
                            ? "নমস্কার, আমি অণু! এই কণ্ঠটি কেমন লাগছে?"
                            : "Hi there, I am Anu. How does this voice sound?");
                    dialog.dismiss();
                })
                .setNegativeButton("বাতিল", null)
                .show();
    }

    private void refreshVoiceLabelsDelayed() {
        tvActiveBnVoice.postDelayed(() -> {
            tvActiveBnVoice.setText(voiceManager.getActiveVoiceLabel(true));
            tvActiveEnVoice.setText(voiceManager.getActiveVoiceLabel(false));
        }, 250);
    }

    private void refreshAllStatus() {
        suppressListeners = true;

        String langMode = AnuSettingsPrefs.getLanguageMode(this);
        if (AnuSettingsPrefs.LANG_EN.equals(langMode)) {
            chipGroupLang.check(R.id.chipLangEn);
        } else if (AnuSettingsPrefs.LANG_BN.equals(langMode)) {
            chipGroupLang.check(R.id.chipLangBn);
        } else {
            chipGroupLang.check(R.id.chipLangAuto);
        }

        switchAutoSpeak.setChecked(AnuSettingsPrefs.isAutoSpeakEnabled(this));
        switchBackgroundVoice.setChecked(AnuAssistantService.isRunning);
        switchFloatingOrb.setChecked(FloatingOrbService.isRunning);
        switchBossMood.setChecked(AnuSettingsPrefs.isRomanticBossMode(this));
        switchVisionMouse.setChecked(com.herabarman.anuai.vision.AnuVisionCursorService.isRunning);
        switchEyeGesture.setChecked(AnuSettingsPrefs.isEyeGestureEnabled(this));
        switchHandGesture.setChecked(AnuSettingsPrefs.isHandGestureEnabled(this));

        float pitch = AnuSettingsPrefs.getTtsPitch(this);
        float rate = AnuSettingsPrefs.getTtsRate(this);
        sliderPitch.setValue(Math.max(0.86f, Math.min(1.20f, pitch)));
        sliderRate.setValue(Math.max(0.76f, Math.min(1.24f, rate)));
        updatePitchLabel(pitch);
        updateRateLabel(rate);

        suppressListeners = false;

        refreshVoiceLabelsDelayed();

        boolean accOk = AnuAccessibilityService.isConnected();
        boolean accSettingOn = AnuAccessibilityService.isAccessibilitySettingEnabled(this);
        if (accOk) {
            applyStatusBadge(badgeAccessibility, true, "চালু ✓", "বন্ধ");
        } else if (accSettingOn) {
            applyStatusBadge(badgeAccessibility, false, "চালু ✓", "পুনরায় দিন");
        } else {
            applyStatusBadge(badgeAccessibility, false, "চালু ✓", "বন্ধ");
        }

        boolean notifOk = AnuNotificationListenerService.isNotificationAccessEnabled(this);
        applyStatusBadge(badgeNotif, notifOk, "চালু ✓", "বন্ধ");

        boolean writeOk = Settings.System.canWrite(this);
        applyStatusBadge(badgeWriteSettings, writeOk, "চালু ✓", "বন্ধ");

        boolean micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        boolean callOk = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED;
        boolean contactsOk = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
        applyStatusBadge(badgeRuntime, micOk && callOk && contactsOk, "সব চালু ✓", "অনুমতি দিন");

        File modelFile = OfflineModelManager.getActiveModelFile(this);
        boolean modelExists = modelFile != null && modelFile.exists() && modelFile.length() > 1024 * 1024;
        String activeModel = AnuSettingsPrefs.getActiveModelName(this);
        String label = activeModel.isEmpty() ? "অফলাইন মডেল" : activeModel;
        if (modelExists) {
            boolean engineReady = new LocalLlmEngine().isModelLoaded();
            String state = engineReady ? "সক্রিয় ও চালু ✓" : "ফাইলে সেভ আছে";
            tvModelStatus.setText("মডেল: " + label + " (" + state + ", " + (modelFile.length() / (1024 * 1024)) + " MB)");
        } else {
            tvModelStatus.setText("সক্রিয় মডেল: কোনো .task মডেল ডাউনলোড করা নেই");
        }
        btnDeleteModel.setVisibility(modelExists ? View.VISIBLE : View.GONE);
    }

    private void applyStatusBadge(TextView badge, boolean ok, String okText, String offText) {
        badge.setText(ok ? okText : offText);
        badge.setTextColor(ContextCompat.getColor(this, ok ? R.color.status_green : R.color.status_amber));
        badge.setBackgroundResource(ok ? R.drawable.bg_chip_active : R.drawable.bg_chip_glass);
    }

    private void updatePitchLabel(float value) {
        String note = (value >= 0.98f && value <= 1.06f) ? " (স্বাভাবিক)" : "";
        tvPitchLabel.setText(String.format(Locale.US, "কণ্ঠের মিষ্টতা (Pitch): %.2fx%s", value, note));
    }

    private void updateRateLabel(float value) {
        tvRateLabel.setText(String.format(Locale.US, "কথা বলার গতি (Speed): %.2fx", value));
    }

    private void requestRuntimePermissions() {
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.RECORD_AUDIO);
        perms.add(Manifest.permission.CALL_PHONE);
        perms.add(Manifest.permission.READ_CONTACTS);
        perms.add(Manifest.permission.READ_CALL_LOG);
        perms.add(Manifest.permission.CAMERA);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        ActivityCompat.requestPermissions(this, perms.toArray(new String[0]), 201);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAllStatus();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (voiceManager != null) voiceManager.shutdown();
        executor.shutdown();
    }
}

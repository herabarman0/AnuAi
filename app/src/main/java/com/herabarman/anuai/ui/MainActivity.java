package com.herabarman.anuai.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.R;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.herabarman.anuai.ai.brain.AnuBrain;
import com.herabarman.anuai.ai.memory.SelfLearningEngine;
import com.herabarman.anuai.automation.accessibility.AnuAccessibilityService;
import com.herabarman.anuai.automation.shizuku.ShizukuHelper;
import com.herabarman.anuai.core.bus.AnuEventBus;
import com.herabarman.anuai.service.AnuAssistantService;
import com.herabarman.anuai.service.FloatingOrbService;
import com.herabarman.anuai.ui.adapter.ChatAdapter;
import com.herabarman.anuai.ui.model.ChatMessage;
import com.herabarman.anuai.ui.view.VoiceOrbView;
import com.herabarman.anuai.voice.stt.OfflineSpeechEngine;
import com.herabarman.anuai.voice.tts.FemaleVoiceManager;
import com.herabarman.anuai.voice.wakeword.WakeWordMatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import rikka.shizuku.Shizuku;

public class MainActivity extends AppCompatActivity implements AnuEventBus.Listener {

    private AnuBrain brain;
    private FemaleVoiceManager localVoice;
    private OfflineSpeechEngine directSpeech;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final List<ChatMessage> chatList = new ArrayList<>();
    private ChatAdapter chatAdapter;
    private RecyclerView rvChat;

    private TextView tvLiveBadge;
    private TextView chipControlMode;
    private TextView chipVoiceService;
    private TextView chipFloatingOrb;
    private TextView tvOrbStatus;
    private VoiceOrbView voiceOrbView;
    private View orbCoreRing;
    private EditText etCommand;

    private final Shizuku.OnRequestPermissionResultListener shizukuListener = (requestCode, grantResult) -> {
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            ShizukuHelper.bind(this);
            Toast.makeText(this, "Shizuku কানেক্ট হয়েছে!", Toast.LENGTH_SHORT).show();
            refreshStatusChips();
        }
    };

    private final ActivityResultLauncher<String[]> modelPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    Toast.makeText(this, "মডেল লোড হচ্ছে...", Toast.LENGTH_SHORT).show();
                    executor.execute(() -> {
                        boolean ok = brain.getLlm().importModelFromUri(this, uri);
                        runOnUiThread(() -> {
                            refreshStatusChips();
                            Toast.makeText(this,
                                    ok ? "ল্যাঙ্গুয়েজ মডেল সফলভাবে যুক্ত হয়েছে!" : "মডেল লোড করা যায়নি (.task ফাইল দিন)",
                                    Toast.LENGTH_LONG).show();
                        });
                    });
                }
            });

    private final ActivityResultLauncher<Intent> speechIntentLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    ArrayList<String> matches = result.getData()
                            .getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                    if (matches != null && !matches.isEmpty()) {
                        handleDirectVoiceResult(matches.get(0));
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        applySafeWindowInsets();

        Shizuku.addRequestPermissionResultListener(shizukuListener);
        AnuEventBus.register(this);

        brain = new AnuBrain(this);
        localVoice = new FemaleVoiceManager(this);

        initViews();
        initDirectSpeech();
        refreshStatusChips();
        requestEssentialPermissions();

        if (chatList.isEmpty()) {
            appendAnuMessage("নমস্কার! আমি অণু। কথা বলার জন্য বড় গোল অরব-এ ট্যাপ করো অথবা নাম ধরে ডাকো।");
        }
    }

    private void applySafeWindowInsets() {
        View root = findViewById(R.id.rootLayout);
        View topBar = findViewById(R.id.topBar);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            topBar.setPadding(
                    topBar.getPaddingLeft(),
                    sysBars.top + dp(10),
                    topBar.getPaddingRight(),
                    topBar.getPaddingBottom()
            );
            v.setPadding(sysBars.left, 0, sysBars.right, sysBars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void initViews() {
        tvLiveBadge = findViewById(R.id.tvLiveBadge);
        chipControlMode = findViewById(R.id.chipControlMode);
        chipVoiceService = findViewById(R.id.chipVoiceService);
        chipFloatingOrb = findViewById(R.id.chipFloatingOrb);
        tvOrbStatus = findViewById(R.id.tvOrbStatus);
        voiceOrbView = findViewById(R.id.voiceOrbView);
        orbCoreRing = findViewById(R.id.orbCoreRing);
        etCommand = findViewById(R.id.etCommand);

        rvChat = findViewById(R.id.rvChat);
        chatAdapter = new ChatAdapter(chatList);
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        rvChat.setLayoutManager(lm);
        rvChat.setAdapter(chatAdapter);

        findViewById(R.id.orbContainer).setOnClickListener(v -> triggerImmediateListen());
        findViewById(R.id.btnMicInput).setOnClickListener(v -> triggerImmediateListen());
        findViewById(R.id.btnSend).setOnClickListener(v -> sendTypedCommand());
        findViewById(R.id.btnTeach).setOnClickListener(v -> showTeachBottomSheet());
        findViewById(R.id.btnPermissions).setOnClickListener(v -> showSetupBottomSheet());

        etCommand.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendTypedCommand();
                return true;
            }
            return false;
        });

        chipVoiceService.setOnClickListener(v -> toggleVoiceService());
        chipFloatingOrb.setOnClickListener(v -> toggleFloatingOrb());
        chipControlMode.setOnClickListener(v -> showSetupBottomSheet());

        findViewById(R.id.quickWifi).setOnClickListener(v -> runCommand("Wi-Fi চালু করো"));
        findViewById(R.id.quickFlash).setOnClickListener(v -> runCommand("ফ্ল্যাশলাইট জ্বালাও"));
        findViewById(R.id.quickBattery).setOnClickListener(v -> runCommand("ব্যাটারি কত?"));
        findViewById(R.id.quickMusic).setOnClickListener(v -> runCommand("গান প্লে করো"));
        findViewById(R.id.quickScreenshot).setOnClickListener(v -> runCommand("স্ক্রিনশট নাও"));
        findViewById(R.id.quickTime).setOnClickListener(v -> runCommand("এখন কয়টা বাজে?"));
    }

    private void initDirectSpeech() {
        directSpeech = new OfflineSpeechEngine(this, new OfflineSpeechEngine.Callback() {
            @Override
            public void onListeningStarted() {
                setOrbMode(VoiceOrbView.Mode.LISTENING, "● শুনছি", "আমি শুনছি... বলো!");
            }

            @Override
            public void onPartialResult(String partialText) {
                if (partialText != null && !partialText.trim().isEmpty()) {
                    tvOrbStatus.setText(partialText);
                }
            }

            @Override
            public void onAudioLevel(float normalizedLevel) {
                voiceOrbView.setAudioLevel(normalizedLevel);
                float scale = 1.0f + normalizedLevel * 0.08f;
                orbCoreRing.setScaleX(scale);
                orbCoreRing.setScaleY(scale);
            }

            @Override
            public void onFinalResult(String text) {
                orbCoreRing.setScaleX(1f);
                orbCoreRing.setScaleY(1f);
                setOrbMode(VoiceOrbView.Mode.IDLE, "● প্রস্তুত", "কথা বলতে ট্যাপ করুন অথবা নাম ধরে ডাকুন");
                handleDirectVoiceResult(text);
            }

            @Override
            public void onError(int errorCode, boolean isFatal) {
                orbCoreRing.setScaleX(1f);
                orbCoreRing.setScaleY(1f);
                setOrbMode(VoiceOrbView.Mode.IDLE, "● প্রস্তুত", "কথা বলতে ট্যাপ করুন অথবা নাম ধরে ডাকুন");
                if (isFatal) {
                    launchSystemSpeechDialogFallback();
                }
            }
        });
    }

    private void handleDirectVoiceResult(String spoken) {
        WakeWordMatcher.MatchResult match = WakeWordMatcher.check(spoken);
        if (match.woken && !match.remainingCommand.isEmpty()) {
            runCommand(match.remainingCommand);
        } else {
            runCommand(spoken);
        }
    }

    private void triggerImmediateListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestEssentialPermissions();
            return;
        }
        if (AnuAssistantService.isRunning) {
            Intent trigger = new Intent(this, AnuAssistantService.class);
            trigger.setAction(AnuAssistantService.ACTION_TRIGGER_LISTEN);
            startService(trigger);
            setOrbMode(VoiceOrbView.Mode.LISTENING, "● শুনছি", "বলো, আমি শুনছি...");
            return;
        }
        if (directSpeech != null && directSpeech.isAvailable()) {
            directSpeech.startOnce(false);
        } else {
            launchSystemSpeechDialogFallback();
        }
    }

    private void launchSystemSpeechDialogFallback() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD");
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "অণুকে কিছু বলুন...");
            speechIntentLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(this, "এই ডিভাইসে ভয়েস ইনপুট পাওয়া যায়নি; নিচে টাইপ করে কথা বলুন।", Toast.LENGTH_SHORT).show();
        }
    }

    private void sendTypedCommand() {
        String cmd = etCommand.getText().toString().trim();
        if (cmd.isEmpty()) return;
        etCommand.setText("");
        runCommand(cmd);
    }

    private void runCommand(String cmd) {
        appendUserMessage(cmd);
        setOrbMode(VoiceOrbView.Mode.THINKING, "● কাজ করছি", "অণু কাজ করছে...");
        executor.execute(() -> {
            String reply = brain.processInput(cmd);
            runOnUiThread(() -> {
                appendAnuMessage(reply);
                setOrbMode(VoiceOrbView.Mode.IDLE, "● প্রস্তুত", "কথা বলতে ট্যাপ করুন অথবা নাম ধরে ডাকুন");
                localVoice.speak(reply);
                refreshStatusChips();
            });
        });
    }

    private void toggleVoiceService() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestEssentialPermissions();
            return;
        }
        Intent svc = new Intent(this, AnuAssistantService.class);
        if (AnuAssistantService.isRunning) {
            stopService(svc);
        } else {
            ContextCompat.startForegroundService(this, svc);
        }
        chipVoiceService.postDelayed(this::refreshStatusChips, 350);
    }

    private void toggleFloatingOrb() {
        if (!Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            Toast.makeText(this, "অন্য অ্যাপের ওপরে ভাসতে Overlay পারমিশন অন করুন", Toast.LENGTH_LONG).show();
            return;
        }
        Intent svc = new Intent(this, FloatingOrbService.class);
        if (FloatingOrbService.isRunning) {
            stopService(svc);
        } else {
            startService(svc);
        }
        chipFloatingOrb.postDelayed(this::refreshStatusChips, 350);
    }

    private void showTeachBottomSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_teach_skill, null);
        sheet.setContentView(view);

        EditText etTrigger = view.findViewById(R.id.etTriggerPhrase);
        EditText etScript = view.findViewById(R.id.etActionScript);
        EditText etReply = view.findViewById(R.id.etReplyText);
        ChipGroup chipGroup = view.findViewById(R.id.chipGroupActions);
        Button btnSave = view.findViewById(R.id.btnSaveSkill);
        LinearLayout container = view.findViewById(R.id.containerMemories);

        for (int i = 0; i < chipGroup.getChildCount(); i++) {
            View child = chipGroup.getChildAt(i);
            if (child instanceof Chip) {
                ((Chip) child).setOnCheckedChangeListener((btn, checked) -> {
                    StringBuilder sb = new StringBuilder();
                    for (int j = 0; j < chipGroup.getChildCount(); j++) {
                        View c = chipGroup.getChildAt(j);
                        if (c instanceof Chip && ((Chip) c).isChecked()) {
                            Object tag = c.getTag();
                            if (tag != null) {
                                if (sb.length() > 0) sb.append(";");
                                sb.append(tag.toString());
                            }
                        }
                    }
                    etScript.setText(sb.toString());
                });
            }
        }

        final Runnable[] refreshHolder = new Runnable[1];
        refreshHolder[0] = () -> {
            container.removeAllViews();
            List<SelfLearningEngine.SkillItem> skills = brain.getMemory().getAllSkills();
            List<SelfLearningEngine.MemoryItem> memories = brain.getMemory().getAllMemories();

            if (skills.isEmpty() && memories.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText("এখনো কোনো কাস্টম স্কিল বা মেমোরি সেভ করা হয়নি।");
                empty.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
                empty.setPadding(0, dp(6), 0, dp(6));
                container.addView(empty);
                return;
            }

            for (SelfLearningEngine.SkillItem s : skills) {
                container.addView(createDeletableRow(
                        "\"" + s.triggerPhrase + "\" → " + s.actionScript + "\nউত্তর: " + s.replyText,
                        () -> {
                            brain.getMemory().deleteSkill(s.id);
                            refreshHolder[0].run();
                        }
                ));
            }
            for (SelfLearningEngine.MemoryItem m : memories) {
                container.addView(createDeletableRow(
                        m.fact,
                        () -> {
                            brain.getMemory().deleteMemory(m.id);
                            refreshHolder[0].run();
                        }
                ));
            }
        };
        refreshHolder[0].run();

        btnSave.setOnClickListener(v -> {
            String phrase = etTrigger.getText().toString().trim();
            String script = etScript.getText().toString().trim();
            String reply = etReply.getText().toString().trim();
            if (phrase.isEmpty()) {
                Toast.makeText(this, "ট্রিগার কথা লিখুন", Toast.LENGTH_SHORT).show();
                return;
            }
            brain.getMemory().teachSkill(phrase, script, reply);
            etTrigger.setText("");
            etScript.setText("");
            etReply.setText("");
            chipGroup.clearCheck();
            refreshHolder[0].run();
            Toast.makeText(this, "নতুন কাজ শিখে নিয়েছি!", Toast.LENGTH_SHORT).show();
        });

        sheet.show();
    }

    private View createDeletableRow(String label, Runnable onDelete) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackgroundResource(R.drawable.bg_chip_glass);
        row.setPadding(dp(12), dp(8), dp(6), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        tv.setTextSize(12f);
        LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tv.setLayoutParams(tvLp);

        ImageButton del = new ImageButton(this);
        del.setImageResource(R.drawable.ic_trash);
        del.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        del.setContentDescription("মুছে ফেলুন");
        del.setMinimumWidth(dp(48));
        del.setMinimumHeight(dp(48));
        del.setOnClickListener(v -> onDelete.run());

        row.addView(tv);
        row.addView(del);
        return row;
    }

    private void showSetupBottomSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_permissions, null);
        sheet.setContentView(view);

        Button btnMic = view.findViewById(R.id.btnPermMic);
        Button btnWrite = view.findViewById(R.id.btnPermWriteSettings);
        Button btnShizuku = view.findViewById(R.id.btnPermShizuku);
        Button btnAcc = view.findViewById(R.id.btnPermAccessibility);
        Button btnOverlay = view.findViewById(R.id.btnPermOverlay);
        Button btnLlm = view.findViewById(R.id.btnImportLlm);
        Button btnTts = view.findViewById(R.id.btnTestFemaleVoice);
        TextView tvSummary = view.findViewById(R.id.tvSetupSummary);

        boolean micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        boolean writeOk = Settings.System.canWrite(this);
        boolean shizukuOk = ShizukuHelper.isShizukuAvailable();
        boolean accOk = AnuAccessibilityService.isConnected();
        boolean overlayOk = Settings.canDrawOverlays(this);
        boolean llmOk = brain.getLlm().isModelLoaded();

        tvSummary.setText(
                "মাইক্রোফোন: " + (micOk ? "চালু ✓" : "বন্ধ") +
                " • ব্রাইটনেস: " + (writeOk ? "চালু ✓" : "বন্ধ") +
                "\nShizuku: " + (shizukuOk ? "যুক্ত ✓" : "বন্ধ") +
                " • Accessibility: " + (accOk ? "চালু ✓" : "বন্ধ") +
                "\nOverlay: " + (overlayOk ? "চালু ✓" : "বন্ধ") +
                " • অফলাইন মডেল: " + (llmOk ? "লোডেড ✓" : "নাই")
        );

        btnMic.setOnClickListener(v -> requestEssentialPermissions());

        btnWrite.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        });

        btnShizuku.setOnClickListener(v -> {
            if (ShizukuHelper.isShizukuAvailable()) {
                ShizukuHelper.bind(this);
                Toast.makeText(this, "Shizuku ইতোমধ্যে কানেক্টেড", Toast.LENGTH_SHORT).show();
            } else if (ShizukuHelper.isShizukuRunning()) {
                ShizukuHelper.requestPermission(101);
            } else {
                Toast.makeText(this, "Shizuku চালু নেই—Accessibility দিয়েই সব কাজ চলবে!", Toast.LENGTH_LONG).show();
            }
        });

        btnAcc.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        btnOverlay.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        });

        btnLlm.setOnClickListener(v -> {
            sheet.dismiss();
            modelPickerLauncher.launch(new String[]{"*/*"});
        });

        btnTts.setOnClickListener(v -> {
            localVoice.speak("হ্যালো, আমি অণু! তোমার কথা শোনার জন্য প্রস্তুত আছি।");
            Toast.makeText(this, "সুন্দর বাংলা কণ্ঠের জন্য ফোনে Google TTS-এর Bangla (BD) প্যাক রাখুন।", Toast.LENGTH_LONG).show();
        });

        sheet.show();
    }

    private void refreshStatusChips() {
        chipControlMode.setText(brain.getControlManager().getActiveModeLabel());
        boolean shizukuOrAcc = ShizukuHelper.isShizukuAvailable() || AnuAccessibilityService.isConnected();
        chipControlMode.setBackgroundResource(shizukuOrAcc ? R.drawable.bg_chip_active : R.drawable.bg_chip_glass);

        if (AnuAssistantService.isRunning) {
            chipVoiceService.setText("ব্যাকগ্রাউন্ড: চালু");
            chipVoiceService.setTextColor(ContextCompat.getColor(this, R.color.status_green));
            chipVoiceService.setBackgroundResource(R.drawable.bg_chip_active);
        } else {
            chipVoiceService.setText("ব্যাকগ্রাউন্ড: বন্ধ");
            chipVoiceService.setTextColor(ContextCompat.getColor(this, R.color.status_amber));
            chipVoiceService.setBackgroundResource(R.drawable.bg_chip_glass);
        }

        if (FloatingOrbService.isRunning) {
            chipFloatingOrb.setText("ফ্লোটিং: চালু");
            chipFloatingOrb.setBackgroundResource(R.drawable.bg_chip_active);
        } else {
            chipFloatingOrb.setText("ফ্লোটিং বাবল");
            chipFloatingOrb.setBackgroundResource(R.drawable.bg_chip_glass);
        }
    }

    private void setOrbMode(VoiceOrbView.Mode mode, String badgeText, String statusText) {
        voiceOrbView.setMode(mode);
        tvLiveBadge.setText(badgeText);
        if (statusText != null) {
            tvOrbStatus.setText(statusText);
        }
    }

    private void appendUserMessage(String text) {
        chatList.add(new ChatMessage(text, true));
        chatAdapter.notifyItemInserted(chatList.size() - 1);
        rvChat.scrollToPosition(chatList.size() - 1);
    }

    private void appendAnuMessage(String text) {
        chatList.add(new ChatMessage(text, false));
        chatAdapter.notifyItemInserted(chatList.size() - 1);
        rvChat.scrollToPosition(chatList.size() - 1);
    }

    private void requestEssentialPermissions() {
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.RECORD_AUDIO);
        perms.add(Manifest.permission.CALL_PHONE);
        perms.add(Manifest.permission.READ_CONTACTS);
        perms.add(Manifest.permission.CAMERA);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        ActivityCompat.requestPermissions(this, perms.toArray(new String[0]), 200);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ShizukuHelper.isShizukuAvailable()) {
            ShizukuHelper.bind(this);
        }
        refreshStatusChips();
    }

    @Override
    public void onUserSpoke(String text) {
        appendUserMessage(text);
    }

    @Override
    public void onAnuReplied(String text) {
        appendAnuMessage(text);
    }

    @Override
    public void onStateChanged(String statusText, boolean active) {
        setOrbMode(active ? VoiceOrbView.Mode.LISTENING : VoiceOrbView.Mode.IDLE,
                active ? "● শুনছি" : "● প্রস্তুত",
                statusText);
        refreshStatusChips();
    }

    @Override
    public void onSpeakingChanged(boolean speaking) {
        setOrbMode(speaking ? VoiceOrbView.Mode.SPEAKING : VoiceOrbView.Mode.IDLE,
                speaking ? "● বলছি" : "● প্রস্তুত",
                null);
    }

    @Override
    public void onAudioLevelChanged(float level) {
        voiceOrbView.setAudioLevel(level);
        float scale = 1.0f + level * 0.08f;
        orbCoreRing.setScaleX(scale);
        orbCoreRing.setScaleY(scale);
    }

    @Override
    public void onPartialSpeech(String partialText) {
        if (partialText != null && !partialText.trim().isEmpty()) {
            tvOrbStatus.setText(partialText);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (directSpeech != null) directSpeech.destroy();
        if (localVoice != null) localVoice.shutdown();
        Shizuku.removeRequestPermissionResultListener(shizukuListener);
        AnuEventBus.unregister(this);
        executor.shutdown();
    }
}

package com.herabarman.anuai.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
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
import com.herabarman.anuai.core.bus.AnuEventBus;
import com.herabarman.anuai.core.config.AnuSettingsPrefs;
import com.herabarman.anuai.service.AnuAssistantService;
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

public class MainActivity extends AppCompatActivity implements AnuEventBus.Listener {

    private AnuBrain brain;
    private FemaleVoiceManager localVoice;
    private OfflineSpeechEngine directSpeech;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final List<ChatMessage> chatList = new ArrayList<>();
    private ChatAdapter chatAdapter;
    private RecyclerView rvChat;

    private TextView tvBrandTitle;
    private TextView tvLiveBadge;
    private TextView bannerEnableControl;
    private TextView tvOrbStatus;
    private VoiceOrbView voiceOrbView;
    private View orbCoreRing;
    private EditText etCommand;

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
        AnuEventBus.register(this);

        brain = new AnuBrain(this);
        localVoice = new FemaleVoiceManager(this);

        initViews();
        initDirectSpeech();
        refreshUiState();
        requestEssentialPermissions();

        if (chatList.isEmpty()) {
            boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
            appendAnuMessage(en
                    ? "Hey Boss! I'm Anu. Tap the orb or call Anu, Anamika, or Maya—I'm all yours!"
                    : "হ্যালো বস! আমি তোমার অণু। কথা বলতে অরব-এ ট্যাপ করো অথবা Anu, Anamika বা Maya বলে আদর করে ডাকো!");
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
        tvBrandTitle = findViewById(R.id.tvBrandTitle);
        tvLiveBadge = findViewById(R.id.tvLiveBadge);
        bannerEnableControl = findViewById(R.id.bannerEnableControl);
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
        findViewById(R.id.btnSettings).setOnClickListener(v -> openSettings());
        bannerEnableControl.setOnClickListener(v -> openSettings());
        tvLiveBadge.setOnClickListener(v -> openSettings());

        etCommand.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendTypedCommand();
                return true;
            }
            return false;
        });
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    private void initDirectSpeech() {
        directSpeech = new OfflineSpeechEngine(this, new OfflineSpeechEngine.Callback() {
            @Override
            public void onListeningStarted() {
                boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(MainActivity.this));
                setOrbMode(VoiceOrbView.Mode.LISTENING,
                        en ? "● Listening" : "● শুনছি",
                        en ? "I'm listening... go ahead!" : "আমি শুনছি... বলো!");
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
                resetOrbToIdle();
                handleDirectVoiceResult(text);
            }

            @Override
            public void onError(int errorCode, boolean isFatal) {
                orbCoreRing.setScaleX(1f);
                orbCoreRing.setScaleY(1f);
                resetOrbToIdle();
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
            boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
            setOrbMode(VoiceOrbView.Mode.LISTENING,
                    en ? "● Listening" : "● শুনছি",
                    en ? "All ears, Boss... speak now!" : "বলো বস, মন দিয়ে শুনছি...");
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
            boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, en ? "en-US" : "bn-BD");
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, en ? "Speak to Anu..." : "অণুকে কিছু বলুন...");
            speechIntentLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(this, "ভয়েস ইনপুট পাওয়া যায়নি; নিচে টাইপ করে কথা বলুন।", Toast.LENGTH_SHORT).show();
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
        boolean en = AnuSettingsPrefs.shouldReplyInEnglish(this, cmd);
        setOrbMode(VoiceOrbView.Mode.THINKING,
                en ? "● Working" : "● কাজ করছি",
                en ? "Working on it..." : "অণু কাজ করছে...");
        executor.execute(() -> {
            String reply = brain.processInput(cmd);
            runOnUiThread(() -> {
                appendAnuMessage(reply);
                resetOrbToIdle();
                localVoice.speak(reply);
                refreshUiState();
            });
        });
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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && sheet.getWindow() != null) {
            sheet.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            sheet.getWindow().getAttributes().setBlurBehindRadius(48);
        }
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

    private void refreshUiState() {
        boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
        tvBrandTitle.setText(en ? "Anu" : "অণু");
        etCommand.setHint(en ? "Type or speak in English / বাংলা..." : "বাংলা বা English-এ বলুন বা লিখুন...");

        boolean accOn = AnuAccessibilityService.isConnected();
        bannerEnableControl.setVisibility(accOn ? View.GONE : View.VISIBLE);
        if (!accOn) {
            bannerEnableControl.setText(en
                    ? "Enable Accessibility in Settings for full voice control →"
                    : "পুরো ফোন নিয়ন্ত্রণ করতে সেটিংস থেকে Accessibility চালু করুন →");
        }
        resetOrbToIdle();
    }

    private void resetOrbToIdle() {
        boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
        setOrbMode(VoiceOrbView.Mode.IDLE,
                en ? "● Ready" : "● প্রস্তুত",
                en ? "Tap or say Anu / Anamika / Maya" : "ট্যাপ করুন অথবা Anu / Anamika / Maya বলে ডাকুন");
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
        perms.add(Manifest.permission.READ_CALL_LOG);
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
        if (localVoice != null) localVoice.refreshCachedVoices();
        if (directSpeech != null) directSpeech.rebuildRecognizerIntent();
        refreshUiState();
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
        refreshUiState();
    }

    @Override
    public void onSpeakingChanged(boolean speaking) {
        boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
        setOrbMode(speaking ? VoiceOrbView.Mode.SPEAKING : VoiceOrbView.Mode.IDLE,
                speaking ? (en ? "● Speaking" : "● বলছি") : (en ? "● Ready" : "● প্রস্তুত"),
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
    public void onSettingsUpdated() {
        if (localVoice != null) localVoice.refreshCachedVoices();
        if (directSpeech != null) directSpeech.rebuildRecognizerIntent();
        refreshUiState();
    }

    @Override
    public void onModelUpdated() {
        if (brain != null) {
            executor.execute(() -> brain.getLlm().init(this));
        }
    }

    @Override
    public void onClearChatRequested() {
        chatList.clear();
        chatAdapter.notifyDataSetChanged();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (directSpeech != null) directSpeech.destroy();
        if (localVoice != null) localVoice.shutdown();
        AnuEventBus.unregister(this);
        executor.shutdown();
    }
}

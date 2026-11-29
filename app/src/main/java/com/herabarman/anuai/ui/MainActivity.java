package com.herabarman.anuai.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.view.KeyEvent;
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
    private final ExecutorService executor = Executors.newCachedThreadPool();

    private final List<ChatMessage> chatList = new ArrayList<>();
    private ChatAdapter chatAdapter;
    private RecyclerView rvChat;

    private TextView tvBrandTitle;
    private TextView tvLiveBadge;
    private TextView bannerEnableControl;
    private TextView tvOrbStatus;
    private TextView btnStopSpeaking;
    private ImageButton btnMicInput;
    private VoiceOrbView voiceOrbView;
    private View orbContainer;
    private View orbCoreRing;
    private EditText etCommand;
    private boolean isSpeakingNow = false;
    private boolean isListeningNow = false;
    private boolean imeCurrentlyVisible = false;

    private final ActivityResultLauncher<Intent> speechIntentLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                AnuEventBus.postPauseBackgroundListening(false);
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

        initViews();
        refreshUiState();

        View root = findViewById(R.id.rootLayout);
        root.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (localVoice == null) {
                localVoice = new FemaleVoiceManager(this);
            }
            if (directSpeech == null) {
                initDirectSpeech();
            }
        });
        root.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) {
                requestEssentialPermissions();
            }
        }, 450L);

        if (chatList.isEmpty()) {
            boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
            appendAnuMessage(en
                    ? "Hey Boss! I'm Anu. Tap the orb or call Anu, Anamika, or Maya—I'm all yours!"
                    : "হ্যালো বস! আমি তোমার অণু। কথা বলতে অরব-এ ট্যাপ করো অথবা Anu, Anamika বা Maya বলে আদর করে ডাকো!");
        }

        handleAutoListenIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleAutoListenIntent(intent);
    }

    private void handleAutoListenIntent(Intent intent) {
        if (intent != null && intent.getBooleanExtra(AnuAssistantService.EXTRA_AUTO_LISTEN, false)) {
            intent.removeExtra(AnuAssistantService.EXTRA_AUTO_LISTEN);
            if (orbCoreRing != null) {
                orbCoreRing.postDelayed(this::triggerImmediateListen, 220L);
            }
        }
    }

    private void applySafeWindowInsets() {
        View root = findViewById(R.id.rootLayout);
        View topBar = findViewById(R.id.topBar);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            boolean imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
            imeCurrentlyVisible = imeVisible;

            int desiredTop = sysBars.top + dp(10);
            if (topBar.getPaddingTop() != desiredTop) {
                topBar.setPadding(
                        topBar.getPaddingLeft(),
                        desiredTop,
                        topBar.getPaddingRight(),
                        topBar.getPaddingBottom()
                );
            }
            if (v.getPaddingLeft() != sysBars.left
                    || v.getPaddingRight() != sysBars.right
                    || v.getPaddingBottom() != sysBars.bottom) {
                v.setPadding(sysBars.left, 0, sysBars.right, sysBars.bottom);
            }

            int orbVis = imeVisible ? View.GONE : View.VISIBLE;
            if (orbContainer != null && orbContainer.getVisibility() != orbVis) {
                orbContainer.setVisibility(orbVis);
            }
            if (tvOrbStatus != null && tvOrbStatus.getVisibility() != orbVis) {
                tvOrbStatus.setVisibility(orbVis);
            }
            if (bannerEnableControl != null) {
                boolean accOn = AnuAccessibilityService.isConnected();
                int bannerVis = (imeVisible || accOn) ? View.GONE : View.VISIBLE;
                if (bannerEnableControl.getVisibility() != bannerVis) {
                    bannerEnableControl.setVisibility(bannerVis);
                }
            }
            if (imeVisible && rvChat != null && !chatList.isEmpty()) {
                rvChat.post(() -> rvChat.scrollToPosition(chatList.size() - 1));
            }
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void initViews() {
        tvBrandTitle = findViewById(R.id.tvBrandTitle);
        tvLiveBadge = findViewById(R.id.tvLiveBadge);
        bannerEnableControl = findViewById(R.id.bannerEnableControl);
        tvOrbStatus = findViewById(R.id.tvOrbStatus);
        btnStopSpeaking = findViewById(R.id.btnStopSpeaking);
        btnMicInput = findViewById(R.id.btnMicInput);
        voiceOrbView = findViewById(R.id.voiceOrbView);
        orbContainer = findViewById(R.id.orbContainer);
        orbCoreRing = findViewById(R.id.orbCoreRing);
        etCommand = findViewById(R.id.etCommand);

        rvChat = findViewById(R.id.rvChat);
        chatAdapter = new ChatAdapter(chatList);
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        rvChat.setLayoutManager(lm);
        rvChat.setAdapter(chatAdapter);

        View.OnClickListener voiceOrStopClick = v -> {
            if (isCurrentlySpeaking()) {
                stopAllSpeaking();
            } else if (isListeningNow) {
                cancelCurrentListen();
            } else {
                triggerImmediateListen();
            }
        };
        View.OnLongClickListener systemVoiceLongClick = v -> {
            stopAllSpeaking();
            isListeningNow = false;
            if (directSpeech != null) directSpeech.pause();
            AnuEventBus.postPauseBackgroundListening(true);
            launchSystemSpeechDialogFallback();
            return true;
        };

        btnStopSpeaking.setOnClickListener(v -> stopAllSpeaking());
        orbContainer.setOnClickListener(voiceOrStopClick);
        orbContainer.setOnLongClickListener(systemVoiceLongClick);
        btnMicInput.setOnClickListener(voiceOrStopClick);
        btnMicInput.setOnLongClickListener(systemVoiceLongClick);

        findViewById(R.id.btnSend).setOnClickListener(v -> sendTypedCommand());
        findViewById(R.id.btnTeach).setOnClickListener(v -> showTeachBottomSheet());
        findViewById(R.id.btnSettings).setOnClickListener(v -> openSettings());
        bannerEnableControl.setOnClickListener(v -> openSettings());
        tvLiveBadge.setOnClickListener(v -> {
            if (isCurrentlySpeaking()) {
                stopAllSpeaking();
            } else {
                openSettings();
            }
        });

        etCommand.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_UNSPECIFIED
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN)) {
                sendTypedCommand();
                return true;
            }
            return false;
        });
        etCommand.setOnKeyListener((v, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN
                    && !event.isShiftPressed()) {
                sendTypedCommand();
                return true;
            }
            return false;
        });
    }

    private void cancelCurrentListen() {
        isListeningNow = false;
        if (directSpeech != null) {
            directSpeech.pause();
        }
        orbCoreRing.setScaleX(1f);
        orbCoreRing.setScaleY(1f);
        AnuEventBus.postPauseBackgroundListening(false);
        resetOrbToIdle();
    }

    private boolean isCurrentlySpeaking() {
        return isSpeakingNow || FemaleVoiceManager.isAnySpeaking()
                || (localVoice != null && localVoice.isSpeaking());
    }

    private void stopAllSpeaking() {
        isSpeakingNow = false;
        if (localVoice != null) {
            localVoice.stop();
        }
        AnuEventBus.postStopSpeakingRequested();
        btnStopSpeaking.setVisibility(View.GONE);
        tvLiveBadge.setTextColor(ContextCompat.getColor(this, R.color.status_green));
        btnMicInput.setColorFilter(android.graphics.Color.parseColor("#E2E8F0"));
        resetOrbToIdle();
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    private void initDirectSpeech() {
        directSpeech = new OfflineSpeechEngine(this, new OfflineSpeechEngine.Callback() {
            @Override
            public void onListeningStarted() {
                isListeningNow = true;
                boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(MainActivity.this));
                setOrbMode(VoiceOrbView.Mode.LISTENING,
                        en ? "● Listening" : "● শুনছি",
                        en ? "I'm listening... speak now!" : "বলো বস, আমি মন দিয়ে শুনছি...");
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
                isListeningNow = false;
                orbCoreRing.setScaleX(1f);
                orbCoreRing.setScaleY(1f);
                AnuEventBus.postPauseBackgroundListening(false);
                resetOrbToIdle();
                handleDirectVoiceResult(text);
            }

            @Override
            public void onError(int errorCode, boolean isFatal) {
                isListeningNow = false;
                orbCoreRing.setScaleX(1f);
                orbCoreRing.setScaleY(1f);
                boolean quickAbort = directSpeech != null && directSpeech.wasQuickAbort();
                if (!OfflineSpeechEngine.isNoSpeechOrTimeout(errorCode) || quickAbort) {
                    resetOrbToIdle();
                    launchSystemSpeechDialogFallback();
                } else {
                    AnuEventBus.postPauseBackgroundListening(false);
                    boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(MainActivity.this));
                    setOrbMode(VoiceOrbView.Mode.IDLE,
                            en ? "● Ready" : "● প্রস্তুত",
                            en ? "Didn't catch that—tap orb to speak" : "কিছু শুনতে পাইনি—আবার ট্যাপ করে বলো বস");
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

        stopAllSpeaking();
        AnuEventBus.postPauseBackgroundListening(true);

        if (directSpeech == null) {
            initDirectSpeech();
        }
        if (directSpeech != null && directSpeech.isAvailable()) {
            isListeningNow = true;
            boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
            setOrbMode(VoiceOrbView.Mode.LISTENING,
                    en ? "● Listening" : "● শুনছি",
                    en ? "Starting mic..." : "মাইক চালু হচ্ছে...");
            // Brief delay ensures background service releases microphone cleanly before foreground STT starts
            orbCoreRing.postDelayed(() -> {
                if (!isFinishing() && directSpeech != null && isListeningNow) {
                    directSpeech.startOnce(false);
                }
            }, AnuAssistantService.isRunning ? 90L : 20L);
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
            AnuEventBus.postPauseBackgroundListening(false);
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
        stopAllSpeaking();
        appendUserMessage(cmd);
        boolean stopSpeechOnly = AnuBrain.isStopSpeechCommand(cmd);
        boolean en = AnuSettingsPrefs.shouldReplyInEnglish(this, cmd);
        setOrbMode(VoiceOrbView.Mode.THINKING,
                en ? "● Working" : "● কাজ করছি",
                en ? "Working on it..." : "অণু কাজ করছে...");
        executor.execute(() -> {
            String reply = brain.processInput(cmd);
            runOnUiThread(() -> {
                appendAnuMessage(reply);
                resetOrbToIdle();
                if (!stopSpeechOnly && localVoice != null) {
                    localVoice.speak(reply);
                }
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
        bannerEnableControl.setVisibility((accOn || imeCurrentlyVisible) ? View.GONE : View.VISIBLE);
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
        List<String> needed = new ArrayList<>();
        String[] candidates = {
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.CAMERA
        };
        for (String perm : candidates) {
            if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                needed.add(perm);
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), 200);
        }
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
    protected void onPause() {
        super.onPause();
        AnuEventBus.postPauseBackgroundListening(false);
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
    }

    @Override
    public void onSpeakingChanged(boolean speaking) {
        isSpeakingNow = speaking;
        boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
        btnStopSpeaking.setVisibility(speaking ? View.VISIBLE : View.GONE);
        if (speaking) {
            tvLiveBadge.setTextColor(android.graphics.Color.parseColor("#FCA5A5"));
            btnMicInput.setColorFilter(android.graphics.Color.parseColor("#FCA5A5"));
            setOrbMode(VoiceOrbView.Mode.SPEAKING,
                    en ? "■ Stop" : "■ থামান",
                    en ? "Speaking... tap orb or Stop to interrupt" : "অণু বলছে... থামাতে অরব বা Stop-এ ট্যাপ করুন");
        } else {
            tvLiveBadge.setTextColor(ContextCompat.getColor(this, R.color.status_green));
            btnMicInput.setColorFilter(android.graphics.Color.parseColor("#E2E8F0"));
            resetOrbToIdle();
        }
    }

    @Override
    public void onStopSpeakingRequested() {
        isSpeakingNow = false;
        if (localVoice != null) {
            localVoice.stop();
        }
        btnStopSpeaking.setVisibility(View.GONE);
        tvLiveBadge.setTextColor(ContextCompat.getColor(this, R.color.status_green));
        btnMicInput.setColorFilter(android.graphics.Color.parseColor("#E2E8F0"));
        resetOrbToIdle();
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

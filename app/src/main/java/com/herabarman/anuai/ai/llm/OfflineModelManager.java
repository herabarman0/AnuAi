package com.herabarman.anuai.ai.llm;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import com.herabarman.anuai.core.bus.AnuEventBus;
import com.herabarman.anuai.core.config.AnuSettingsPrefs;
import com.herabarman.anuai.core.config.AppConstants;
import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONObject;

public class OfflineModelManager {

    public static class ModelCatalogItem {
        public final String id;
        public final String title;
        public final String sizeLabel;
        public final String subtitleBn;
        public final String subtitleEn;
        public final String repoId;
        public final String directUrl;

        public ModelCatalogItem(String id, String title, String sizeLabel,
                                String subtitleBn, String subtitleEn,
                                String repoId, String directUrl) {
            this.id = id;
            this.title = title;
            this.sizeLabel = sizeLabel;
            this.subtitleBn = subtitleBn;
            this.subtitleEn = subtitleEn;
            this.repoId = repoId;
            this.directUrl = directUrl;
        }
    }

    public interface DownloadCallback {
        void onProgress(long downloadedBytes, long totalBytes, int percent);
        void onSuccess(String modelTitle);
        void onError(String message);
        void onCancelled();
    }

    public static class SavedModelInfo {
        public final File file;
        public final String displayName;
        public final long sizeBytes;
        public final boolean isActive;

        public SavedModelInfo(File file, String displayName, long sizeBytes, boolean isActive) {
            this.file = file;
            this.displayName = displayName;
            this.sizeBytes = sizeBytes;
            this.isActive = isActive;
        }
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile boolean isDownloading = false;

    public static List<ModelCatalogItem> getCatalog() {
        List<ModelCatalogItem> list = new ArrayList<>();
        list.add(new ModelCatalogItem(
                "smollm_135m",
                "SmolLM 135M (Mini)",
                "~150 MB",
                "হালকা ও দ্রুত — বেসিক ইংরেজি চ্যাটের জন্য",
                "Tiny & fast test model for basic English chat",
                "litert-community/SmolLM-135M-Instruct",
                null
        ));
        list.add(new ModelCatalogItem(
                "qwen25_05b",
                "Qwen 2.5 0.5B (Fast)",
                "~520 MB",
                "দ্রুত ও স্মার্ট — দৈনন্দিন বাংলা-ইংরেজি কথোপকথন",
                "Balanced speed and quality for daily chat",
                "litert-community/Qwen2.5-0.5B-Instruct",
                null
        ));
        list.add(new ModelCatalogItem(
                "qwen25_15b",
                "Qwen 2.5 1.5B (Smart)",
                "~1.6 GB",
                "উন্নত বুদ্ধিমত্তা — বাংলা ও ইংরেজিতে নিখুঁত উত্তর",
                "Smart offline assistant for Bengali & English",
                "litert-community/Qwen2.5-1.5B-Instruct",
                null
        ));
        list.add(new ModelCatalogItem(
                "phi4_mini",
                "Phi-4 Mini Instruct (Pro)",
                "~2.8 GB",
                "হাই-কোয়ালিটি রিজনিং — ৬+ GB র‍্যাম ফোনের জন্য",
                "High-capability reasoning for 6GB+ RAM devices",
                "litert-community/Phi-4-mini-instruct",
                null
        ));
        return list;
    }

    public static File getModelsDir(Context context) {
        File dir = new File(context.getFilesDir(), "anu_models");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        // Migrate legacy single-file model if present so existing users never lose it
        File legacy = new File(context.getFilesDir(), AppConstants.OFFLINE_LLM_FILENAME);
        if (legacy.exists() && legacy.length() > 1024 * 1024) {
            File migrated = new File(dir, "saved_legacy.task");
            if (!migrated.exists()) {
                legacy.renameTo(migrated);
                AnuSettingsPrefs.setActiveModelPath(context, migrated.getAbsolutePath());
            }
        }
        return dir;
    }

    public static File getModelFileForCatalogId(Context context, String catalogId) {
        String safeId = (catalogId == null || catalogId.trim().isEmpty())
                ? "custom_" + System.currentTimeMillis()
                : catalogId.replaceAll("[^a-zA-Z0-9_\\-]", "_");
        return new File(getModelsDir(context), safeId + ".task");
    }

    public static boolean isCatalogModelDownloaded(Context context, String catalogId) {
        File f = getModelFileForCatalogId(context, catalogId);
        return f.exists() && f.length() > 1024 * 1024;
    }

    public static File getActiveModelFile(Context context) {
        getModelsDir(context); // ensure legacy migration runs
        String savedPath = AnuSettingsPrefs.getActiveModelPath(context);
        if (savedPath != null && !savedPath.isEmpty()) {
            File f = new File(savedPath);
            if (f.exists() && f.length() > 1024 * 1024) {
                return f;
            }
        }
        // Fallback: check legacy path or any downloaded .task file in anu_models
        File legacy = new File(context.getFilesDir(), AppConstants.OFFLINE_LLM_FILENAME);
        if (legacy.exists() && legacy.length() > 1024 * 1024) {
            return legacy;
        }
        File[] files = getModelsDir(context).listFiles((dir, name) -> name.endsWith(".task"));
        if (files != null && files.length > 0) {
            File newest = files[0];
            for (File f : files) {
                if (f.lastModified() > newest.lastModified()) newest = f;
            }
            if (newest.length() > 1024 * 1024) {
                AnuSettingsPrefs.setActiveModelPath(context, newest.getAbsolutePath());
                return newest;
            }
        }
        return null;
    }

    public static List<SavedModelInfo> listExtraSavedModels(Context context) {
        File dir = getModelsDir(context);
        File active = getActiveModelFile(context);
        String activePath = active != null ? active.getAbsolutePath() : "";
        List<ModelCatalogItem> catalog = getCatalog();

        List<SavedModelInfo> extras = new ArrayList<>();
        File[] files = dir.listFiles((d, name) -> name.endsWith(".task"));
        if (files == null) return extras;

        for (File f : files) {
            if (f.length() < 1024 * 1024) continue;
            boolean inCatalog = false;
            for (ModelCatalogItem item : catalog) {
                if ((item.id + ".task").equals(f.getName())) {
                    inCatalog = true;
                    break;
                }
            }
            if (!inCatalog) {
                String label = f.getName().replace(".task", "").replace("_", " ");
                if (label.startsWith("saved legacy")) label = "Saved .task Model";
                extras.add(new SavedModelInfo(f, label, f.length(), f.getAbsolutePath().equals(activePath)));
            }
        }
        return extras;
    }

    public boolean isDownloading() {
        return isDownloading;
    }

    public void cancelDownload() {
        cancelled.set(true);
    }

    public static boolean isModelInstalled(Context context) {
        File f = getActiveModelFile(context);
        return f != null && f.exists() && f.length() > 1024 * 1024;
    }

    public static boolean activateSavedModel(Context context, File file, String title) {
        if (file == null || !file.exists() || file.length() < 1024 * 1024) {
            return false;
        }
        LocalLlmEngine engine = new LocalLlmEngine();
        return engine.loadSpecificModelFile(context, file, title);
    }

    public static boolean deleteSavedModel(Context context, File file) {
        if (file == null) return true;
        File currentActive = getActiveModelFile(context);
        boolean deletingActive = currentActive != null && currentActive.getAbsolutePath().equals(file.getAbsolutePath());
        if (deletingActive) {
            LocalLlmEngine.closeSharedModel();
            AnuSettingsPrefs.setActiveModelPath(context, "");
            AnuSettingsPrefs.setActiveModelName(context, "");
        }
        boolean deleted = !file.exists() || file.delete();
        if (deletingActive) {
            // Auto-fallback to another saved model if one exists on disk
            File next = getActiveModelFile(context);
            if (next != null) {
                String nextTitle = findCatalogTitleByFilename(next.getName());
                activateSavedModel(context, next, nextTitle);
            } else {
                AnuEventBus.postModelUpdated();
            }
        }
        return deleted;
    }

    private static String findCatalogTitleByFilename(String filename) {
        for (ModelCatalogItem item : getCatalog()) {
            if ((item.id + ".task").equals(filename)) {
                return item.title;
            }
        }
        return filename.replace(".task", "");
    }

    public static boolean deleteInstalledModel(Context context) {
        return deleteSavedModel(context, getActiveModelFile(context));
    }

    public void startDownload(Context context, ModelCatalogItem item, DownloadCallback callback) {
        if (isDownloading) {
            postError(callback, "একটি ডাউনলোড ইতোমধ্যে চলছে।");
            return;
        }
        cancelled.set(false);
        isDownloading = true;

        new Thread(() -> {
            File targetFile = getModelFileForCatalogId(context, item.id);
            File partFile = new File(getModelsDir(context), item.id + ".task.part");
            try {
                String resolvedUrl = item.directUrl;
                if (resolvedUrl == null || resolvedUrl.isEmpty()) {
                    resolvedUrl = discoverTaskUrlFromRepo(item.repoId);
                }
                if (resolvedUrl == null) {
                    postError(callback, item.title + " এর .task ফাইল সার্ভারে পাওয়া যায়নি।");
                    return;
                }

                HttpURLConnection conn = openWithRedirects(resolvedUrl);
                int code = conn.getResponseCode();
                if (code == 404 && item.repoId != null) {
                    conn.disconnect();
                    String fallbackUrl = discoverTaskUrlFromRepo(item.repoId);
                    if (fallbackUrl != null) {
                        conn = openWithRedirects(fallbackUrl);
                        code = conn.getResponseCode();
                    }
                }
                if (code < 200 || code >= 300) {
                    conn.disconnect();
                    postError(callback, "ডাউনলোড ব্যর্থ হয়েছে (HTTP " + code + ")। ইন্টারনেট সংযোগ দেখুন।");
                    return;
                }

                String cType = conn.getContentType();
                if (cType != null && (cType.contains("text/html") || cType.contains("application/json"))) {
                    conn.disconnect();
                    postError(callback, "সার্ভার থেকে সঠিক .task ফাইল পাওয়া যায়নি (URL বা অ্যাক্সেস চেক করুন)।");
                    return;
                }

                long totalBytes = conn.getContentLengthLong();
                if (totalBytes > 0 && !hasEnoughStorage(context, totalBytes + (50L * 1024 * 1024))) {
                    conn.disconnect();
                    postError(callback, "ফোনে পর্যাপ্ত স্টোরেজ খালি নেই।");
                    return;
                }

                streamToFile(conn, partFile, targetFile, totalBytes, item.title, context, callback);
            } catch (Exception e) {
                if (partFile.exists()) partFile.delete();
                if (cancelled.get()) {
                    postCancelled(callback);
                } else {
                    postError(callback, "ডাউনলোডে সমস্যা হয়েছে: " + (e.getMessage() != null ? e.getMessage() : "নেটওয়ার্ক ত্রুটি"));
                }
            } finally {
                isDownloading = false;
            }
        }).start();
    }

    public void startCustomUrlDownload(Context context, String customUrl, DownloadCallback callback) {
        if (isDownloading) {
            postError(callback, "একটি ডাউনলোড ইতোমধ্যে চলছে।");
            return;
        }
        String trimmed = customUrl == null ? "" : customUrl.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            postError(callback, "সঠিক http:// বা https:// .task লিংক দিন।");
            return;
        }
        String customId = "custom_" + Math.abs(trimmed.hashCode());
        ModelCatalogItem custom = new ModelCatalogItem(
                customId,
                "Custom .task Model",
                "",
                "", "", null, trimmed
        );
        startDownload(context, custom, callback);
    }

    private void streamToFile(HttpURLConnection conn, File partFile, File targetFile,
                              long totalBytes, String modelTitle, Context context,
                              DownloadCallback callback) throws Exception {
        if (partFile.exists()) partFile.delete();

        try (InputStream in = new BufferedInputStream(conn.getInputStream(), 32768);
             FileOutputStream out = new FileOutputStream(partFile)) {

            byte[] buffer = new byte[32768];
            long downloaded = 0;
            long lastNotifyTime = 0;
            int read;

            while ((read = in.read(buffer)) != -1) {
                if (cancelled.get()) {
                    out.flush();
                    partFile.delete();
                    conn.disconnect();
                    postCancelled(callback);
                    return;
                }
                out.write(buffer, 0, read);
                downloaded += read;

                long now = System.currentTimeMillis();
                if (now - lastNotifyTime >= 150) {
                    lastNotifyTime = now;
                    int pct = (totalBytes > 0) ? (int) Math.min(100, (downloaded * 100L) / totalBytes) : -1;
                    final long dBytes = downloaded;
                    mainHandler.post(() -> callback.onProgress(dBytes, totalBytes, pct));
                }
            }
            out.flush();
        } finally {
            conn.disconnect();
        }

        if (partFile.length() < 1024 * 1024) {
            partFile.delete();
            postError(callback, "ডাউনলোড করা ফাইলটি সঠিক .task মডেল নয়।");
            return;
        }

        if (targetFile.exists()) targetFile.delete();
        if (!partFile.renameTo(targetFile)) {
            postError(callback, "মডেল ফাইল সেভ করা যায়নি।");
            return;
        }

        // MediaPipe ইঞ্জিনে তাৎক্ষণিক সিঙ্গেলটন লোড যাচাই ও সেভ (অন্য মডেল ডিলিট না করেই)
        LocalLlmEngine engine = new LocalLlmEngine();
        boolean loaded = engine.loadSpecificModelFile(context, targetFile, modelTitle);
        if (!loaded) {
            AnuSettingsPrefs.setActiveModelPath(context, targetFile.getAbsolutePath());
            AnuSettingsPrefs.setActiveModelName(context, modelTitle);
            AnuEventBus.postModelUpdated();
            String err = LocalLlmEngine.getLastLoadError();
            postError(callback, modelTitle + " সেভ হয়েছে, কিন্তু ফোনের RAM/ইঞ্জিনে লোড হয়নি"
                    + (err.isEmpty() ? "" : ": " + err));
            return;
        }

        mainHandler.post(() -> callback.onSuccess(modelTitle));
    }

    private String discoverTaskUrlFromRepo(String repoId) {
        if (repoId == null || repoId.isEmpty()) return null;
        try {
            String apiUrl = "https://huggingface.co/api/models/" + repoId + "/tree/main";
            HttpURLConnection conn = openWithRedirects(apiUrl);
            if (conn.getResponseCode() != 200) {
                conn.disconnect();
                return null;
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
            } finally {
                conn.disconnect();
            }

            JSONArray arr = new JSONArray(sb.toString());
            String bestTaskPath = null;
            int bestScore = Integer.MIN_VALUE;

            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String path = obj.optString("path", "");
                if (!path.toLowerCase(Locale.ROOT).endsWith(".task")) continue;

                String lower = path.toLowerCase(Locale.ROOT);
                int score = 0;
                if (lower.contains("q8")) score += 50;
                else if (lower.contains("q4")) score += 40;
                else if (lower.contains("f16")) score += 20;
                else if (lower.contains("f32")) score -= 20;

                if (lower.contains("ekv1280")) score += 20;
                if (lower.contains("ekv4096")) score += 10;

                if (score > bestScore) {
                    bestScore = score;
                    bestTaskPath = path;
                }
            }

            if (bestTaskPath != null) {
                return "https://huggingface.co/" + repoId + "/resolve/main/" + bestTaskPath;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private HttpURLConnection openWithRedirects(String urlStr) throws Exception {
        String current = urlStr;
        for (int hops = 0; hops < 6; hops++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(45000);
            conn.setRequestProperty("User-Agent", "AnuAi-Android/1.0");
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) break;
                URL base = new URL(current);
                current = new URL(base, loc).toString();
                continue;
            }
            return conn;
        }
        throw new Exception("Too many redirects");
    }

    private boolean hasEnoughStorage(Context context, long requiredBytes) {
        try {
            StatFs stat = new StatFs(context.getFilesDir().getPath());
            long avail = stat.getAvailableBlocksLong() * stat.getBlockSizeLong();
            return avail >= requiredBytes;
        } catch (Exception e) {
            return true;
        }
    }

    private void postError(DownloadCallback cb, String msg) {
        mainHandler.post(() -> cb.onError(msg));
    }

    private void postCancelled(DownloadCallback cb) {
        mainHandler.post(cb::onCancelled);
    }
}

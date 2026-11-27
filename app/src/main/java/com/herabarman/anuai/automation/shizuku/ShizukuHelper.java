package com.herabarman.anuai.automation.shizuku;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import com.herabarman.anuai.IAnuShellService;
import rikka.shizuku.Shizuku;

public class ShizukuHelper {

    private static IAnuShellService shellService;
    private static boolean binding = false;

    public static boolean isShizukuRunning() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isShizukuAvailable() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void requestPermission(int requestCode) {
        try {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(requestCode);
            }
        } catch (Throwable ignored) {}
    }

    public static void bind(Context context) {
        if (!isShizukuAvailable() || shellService != null || binding) return;
        binding = true;

        try {
            Shizuku.UserServiceArgs serviceArgs = new Shizuku.UserServiceArgs(
                    new ComponentName(context.getPackageName(), AnuShizukuService.class.getName()))
                    .daemon(false)
                    .processNameSuffix("anu_shell")
                    .debuggable(false)
                    .version(1);

            Shizuku.bindUserService(serviceArgs, new ServiceConnection() {
                @Override
                public void onServiceConnected(ComponentName name, IBinder service) {
                    binding = false;
                    shellService = IAnuShellService.Stub.asInterface(service);
                }

                @Override
                public void onServiceDisconnected(ComponentName name) {
                    binding = false;
                    shellService = null;
                }
            });
        } catch (Throwable t) {
            binding = false;
        }
    }

    public static String runCommand(String cmd) {
        try {
            if (shellService != null) {
                return shellService.exec(cmd);
            }
        } catch (Exception ignored) {}
        return null;
    }
}

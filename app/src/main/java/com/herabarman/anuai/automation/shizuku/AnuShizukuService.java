package com.herabarman.anuai.automation.shizuku;

import com.herabarman.anuai.IAnuShellService;
import java.io.BufferedReader;
import java.io.InputStreamReader;

public class AnuShizukuService extends IAnuShellService.Stub {

    @Override
    public void destroy() {
        System.exit(0);
    }

    @Override
    public String exec(String command) {
        StringBuilder output = new StringBuilder();
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"sh", "-c", command});
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append("\n");
            }
            process.waitFor();
        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        }
        return output.toString().trim();
    }
}

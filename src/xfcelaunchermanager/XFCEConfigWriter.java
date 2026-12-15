/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package xfcelaunchermanager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 *
 * @author knathan
 */
public class XFCEConfigWriter {
    private static final String CHANNEL = "xfce4-panel";

    public void saveArray(int launcher, List<String> items) throws Exception {
        String path = "/plugins/plugin-" + launcher + "/items";

        if (items.isEmpty()) {
            execute("xfconf-query", "-c", CHANNEL, "-p", path, "--reset");
            return;
        }

        List<String> command = new ArrayList<>();
        Collections.addAll(command, "xfconf-query", "-c", CHANNEL, "-p", path,
                           "--create", "--force-array");

        for (String item : items) {
            Collections.addAll(command, "--type", "string", "--set", item);
        }

        execute(command.toArray(new String[0]));
    }

    private void execute(String... command)
            throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .start();

        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append('\n');
            }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IOException("xfconf-query exited with code " + exitCode
                    + ": " + output.toString().trim());
        }
    }
}
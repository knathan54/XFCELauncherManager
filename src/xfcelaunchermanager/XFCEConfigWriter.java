/*
 * Copyright (C) 2026 Kevin Nathan, Project 54 Enterprises
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

/**
 *
 * @author Kevin Nathan, Project 54 Enterprises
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
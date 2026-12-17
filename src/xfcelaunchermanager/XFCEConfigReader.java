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


import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

public class XFCEConfigReader {

    private static final String CHANNEL = "xfce4-panel";

    private final Path base = Paths.get(
        System.getProperty("user.home"),
        ".config/xfce4/panel"
    );

    // Execute an XFCE command.

    private String execute(String... args) throws Exception {

        ProcessBuilder pb = new ProcessBuilder(args);
        pb.redirectErrorStream(true);

        Process process = pb.start();

        StringBuilder output = new StringBuilder();

        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(
                    process.getInputStream(),
                    StandardCharsets.UTF_8))) {

            String line;

            while ((line = br.readLine()) != null)
                output.append(line).append("\n");
        }

        int result = process.waitFor();

        if (result != 0)
            throw new IOException(output.toString());

        return output.toString();
    }

    // Read an XFCE configuration property.

    private String property(String path) throws Exception {

        return execute(
            "xfconf-query",
            "-c", CHANNEL,
            "-p", path
        );
    }

    // Read an XFCE array.

    public List<String> readArray(String path) throws Exception {

        String output = property(path);

        List<String> values = new ArrayList<>();

        for (String line : output.split("\\R")) {

            line = line.trim();

            if (line.isEmpty())
                continue;

            if (line.startsWith("Value is an array"))
                continue;

            values.add(line);
        }

        return values;
    }

    // Return all configured panel IDs.

    public List<Integer> getPanelIDs() throws Exception {

        List<Integer> ids = new ArrayList<>();

        for (String value : readArray("/panels"))
            ids.add(Integer.parseInt(value));

        return ids;
    }

    // Return all plugin IDs belonging to a panel.

    public List<Integer> getPanelPluginIDs(
            int panelID) throws Exception {

        List<Integer> ids = new ArrayList<>();

        String path =
            "/panels/panel-" + panelID + "/plugin-ids";

        for (String value : readArray(path))
            ids.add(Integer.parseInt(value));

        return ids;
    }

    // Return a plugin's type.

    public String getPluginType(int id) throws Exception {

        String output = property("/plugins/plugin-" + id);

        output = output.trim();

        if (output.startsWith("Value is "))
            output = output.substring(9).trim();

        if (output.startsWith("\"") && output.endsWith("\""))
            output = output.substring(1, output.length() - 1);

        return output;
    }

    // Return only Launcher plugin IDs for a panel.

    public List<Integer> getLauncherIDs(
            int panelID) throws Exception {

        List<Integer> launchers = new ArrayList<>();

        for (int id : getPanelPluginIDs(panelID)) {

            if ("launcher".equals(getPluginType(id)))
                launchers.add(id);
        }

        return launchers;
    }

    // Return the desktop filenames inside a Launcher.

    public List<String> getLauncherItems(
            int launcherID) throws Exception {

        String path =
            "/plugins/plugin-" + launcherID + "/items";

        return readArray(path);
    }

    // Return the display name from a desktop file.

    public String getDesktopName(
            int launcherID,
            String filename) throws IOException {

        Path file = base.resolve(
            "launcher-" + launcherID).resolve(filename);

        if (!Files.exists(file))
            return filename;

        for (String line : Files.readAllLines(
                file, StandardCharsets.UTF_8)) {

            if (line.startsWith("Name="))
                return line.substring(5);
        }

        return filename;
    }
    
    public String getPanelLocation(int panelID) {
    try {
        String position = property(
                "/panels/panel-" + panelID + "/position");

        int p = Integer.parseInt(
                position.trim().split(";")[0].substring(2));

        switch (p) {
            case 0:
                return "Floating";
            case 1:
            case 3:
                return "Right";
            case 2:
                return "Top Right";
            case 4:
                return "Bottom Right";
            case 5:
            case 7:
                return "Left";
            case 6:
                return "Top Left";
            case 8:
                return "Bottom Left";
            case 9:
            case 11:
                return "Top";
            case 10:
            case 12:
                return "Bottom";
            default:
                return "Unknown";
        }
    } catch (Exception e) {
        return "Unknown";
    }    
}
    
    public String getLauncherName(int launcherID) {
    try {
        List<String> items = getLauncherItems(launcherID);

        if (items.isEmpty()) {
            return "Empty";
        }

        return getDesktopName(launcherID, items.get(0));

    } catch (Exception e) {
        return "Unavailable";
    }
}
    
}

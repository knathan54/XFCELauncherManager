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

import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.*;
import java.awt.datatransfer.*;
import java.util.HashMap;
import java.util.Map;

public class XFCELauncherManager extends JFrame {

    private final XFCEConfigReader config = new XFCEConfigReader();
    private final XFCEConfigWriter writer = new XFCEConfigWriter();

    private static final String CHANNEL = "xfce4-panel";

    private final Path base = Paths.get(
            System.getProperty("user.home"),
            ".config/xfce4/panel"
    );

    private final JComboBox<Integer> panelBox = new JComboBox<>();
    private final JComboBox<Integer> launcherA = new JComboBox<>();
    private final JComboBox<Integer> launcherB = new JComboBox<>();

    private final Map<Integer, String> panelLocations
            = new HashMap<>();
    private final Map<Integer, String> launcherNames
            = new HashMap<>();

    private final DefaultListModel<Item> modelA
            = new DefaultListModel<>();
    private final DefaultListModel<Item> modelB
            = new DefaultListModel<>();

    private final JList<Item> listA = new JList<>(modelA);
    private final JList<Item> listB = new JList<>(modelB);

    private boolean loading = false;

    public XFCELauncherManager() {

        super("XFCE Launcher Manager");

        setSize(900, 550);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        buildGUI();
        loadPanels();
    }

    private void buildGUI() {

        setLayout(new BorderLayout(8, 8));

        // Enable drag-and-drop between Launchers.
        listA.setDragEnabled(true);
        listB.setDragEnabled(true);

        listA.setDropMode(DropMode.ON);
        listB.setDropMode(DropMode.ON);

        listA.setTransferHandler(new LauncherTransferHandler(true));
        listB.setTransferHandler(new LauncherTransferHandler(false));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));

        top.add(new JLabel("Panel:"));
        top.add(panelBox);

        add(top, BorderLayout.NORTH);

        JPanel center = new JPanel(new GridLayout(1, 2, 10, 0));

        center.add(createLauncherPanel(
                "Launcher A", launcherA, listA));

        center.add(createLauncherPanel(
                "Launcher B", launcherB, listB));

        add(center, BorderLayout.CENTER);

        JPanel buttons = new JPanel();

        addButton(buttons, "A → B", e -> moveItem(true));
        addButton(buttons, "B → A", e -> moveItem(false));

        addButton(buttons, "A Up", e -> reorder(true, -1));
        addButton(buttons, "A Down", e -> reorder(true, 1));

        addButton(buttons, "B Up", e -> reorder(false, -1));
        addButton(buttons, "B Down", e -> reorder(false, 1));

        addButton(buttons, "Refresh", e -> refresh());

        add(buttons, BorderLayout.SOUTH);

        panelBox.addActionListener(e -> {
            if (!loading) {
                loadLaunchers();
            }
        });

        launcherA.addActionListener(e -> {
            if (!loading) {
                loadItems(true);
            }
        });

        launcherB.addActionListener(e -> {
            if (!loading) {
                loadItems(false);
            }
        });

        panelBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(
                    JList<?> list, Object value, int index,
                    boolean isSelected, boolean cellHasFocus) {

                super.getListCellRendererComponent(
                        list, value, index, isSelected, cellHasFocus);

                if (value instanceof Integer) {
                    int id = (Integer) value;

                    setText("Panel " + id + " - "
                            + panelLocations.getOrDefault(id, "Unknown"));
                }

                return this;
            }
        });
        DefaultListCellRenderer launcherRenderer
                = new DefaultListCellRenderer() {

            @Override
            public java.awt.Component getListCellRendererComponent(
                    JList<?> list, Object value, int index,
                    boolean isSelected, boolean cellHasFocus) {

                super.getListCellRendererComponent(
                        list, value, index, isSelected, cellHasFocus);

                if (value instanceof Integer) {
                    int id = (Integer) value;

                    setText("Launcher " + id + " - "
                            + launcherNames.getOrDefault(id, "Unknown"));
                }

                return this;
            }
        };

        launcherA.setRenderer(launcherRenderer);
        launcherB.setRenderer(launcherRenderer);

    }

    private JPanel createLauncherPanel(
            String title,
            JComboBox<Integer> combo,
            JList<Item> list) {

        JPanel p = new JPanel(new BorderLayout(5, 5));

        p.setBorder(
                BorderFactory.createTitledBorder(title));

        list.setSelectionMode(
                ListSelectionModel.SINGLE_SELECTION);

        combo.setPreferredSize(new Dimension(150, 28));

        p.add(combo, BorderLayout.NORTH);
        p.add(new JScrollPane(list), BorderLayout.CENTER);

        return p;
    }

    private void addButton(
            JPanel panel,
            String name,
            java.awt.event.ActionListener action) {

        JButton button = new JButton(name);
        button.addActionListener(action);
        panel.add(button);
    }

    // Execute external XFCE commands.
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

            while ((line = br.readLine()) != null) {
                output.append(line).append("\n");
            }
        }

        int result = process.waitFor();

        if (result != 0) {
            throw new IOException(output.toString());
        }

        return output.toString();
    }

    // Read an XFCE string or integer array.
    // Read panel IDs.
    private void loadPanels() {

        loading = true;

        try {

            panelBox.removeAllItems();

            panelLocations.clear();
            for (int id : config.getPanelIDs()) {
                panelLocations.put(id, config.getPanelLocation(id));
                panelBox.addItem(id);
            }

        } catch (Exception ex) {
            error(ex);
        }

        loading = false;

        loadLaunchers();
    }

    // Find only Launcher plugins belonging to selected panel.
    private void loadLaunchers() {

        if (panelBox.getSelectedItem() == null) {
            return;
        }

        loading = true;

        try {

            int panel = (Integer) panelBox.getSelectedItem();

            List<Integer> launchers
                    = config.getLauncherIDs(panel);

            launcherA.removeAllItems();
            launcherB.removeAllItems();

            launcherNames.clear();
            for (int id : launchers) {
                launcherNames.put(id, config.getLauncherName(id));
                launcherA.addItem(id);
                launcherB.addItem(id);
            }

            if (launchers.size() > 1) {
                launcherB.setSelectedIndex(1);
            }

        } catch (Exception ex) {
            error(ex);
        }

        loading = false;

        loadItems(true);
        loadItems(false);
    }

    // Display individual applications inside a Launcher.
    private void loadItems(boolean sideA) {

        JComboBox<Integer> combo
                = sideA ? launcherA : launcherB;

        DefaultListModel<Item> model
                = sideA ? modelA : modelB;

        model.clear();

        if (combo.getSelectedItem() == null) {
            return;
        }

        int id = (Integer) combo.getSelectedItem();

        try {

            for (String filename : config.getLauncherItems(id)) {

                String name
                        = config.getDesktopName(id, filename);

                model.addElement(new Item(filename, name));

                launcherNames.put(id, config.getLauncherName(id));

                launcherA.repaint();
                launcherB.repaint();
            }

        } catch (Exception ex) {
            error(ex);
        }
    }

    // Back up the complete panel configuration.
    private void backup() throws Exception {

        Path xml = Paths.get(
                System.getProperty("user.home"),
                ".config/xfce4/xfconf/xfce-perchannel-xml",
                "xfce4-panel.xml"
        );

        String stamp = Long.toString(System.currentTimeMillis());

        Path backupRoot = Paths.get(
                System.getProperty("user.home"),
                ".config/xfce4",
                "panel-manager-backups",
                stamp
        );

        Files.createDirectories(backupRoot);

        if (Files.exists(xml)) {
            Files.copy(
                    xml,
                    backupRoot.resolve("xfce4-panel.xml")
            );
        }

        if (Files.exists(base)) {

            Path destination = backupRoot.resolve("panel");

            Files.walkFileTree(base,
                    new SimpleFileVisitor<Path>() {

                @Override
                public FileVisitResult preVisitDirectory(
                        Path dir,
                        BasicFileAttributes attrs)
                        throws IOException {

                    Files.createDirectories(
                            destination.resolve(base.relativize(dir)));

                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(
                        Path file,
                        BasicFileAttributes attrs)
                        throws IOException {

                    Files.copy(file,
                            destination.resolve(base.relativize(file)));

                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }

    // Move an individual desktop shortcut.
    private void moveItem(boolean fromA) {

        JList<Item> sourceList
                = fromA ? listA : listB;

        Item selected = sourceList.getSelectedValue();

        if (selected == null) {
            return;
        }

        int sourceID = (Integer) (fromA ? launcherA : launcherB).getSelectedItem();

        int destID = (Integer) (fromA ? launcherB : launcherA).getSelectedItem();

        moveItem(sourceID, destID, selected.filename);
    }

    private void moveItem(int sourceID, int destID, String filename) {

        if (sourceID == destID) {
            JOptionPane.showMessageDialog(this,
                    "Select two different Launchers.");
            return;
        }

        Path sourceFile = base.resolve(
                "launcher-" + sourceID).resolve(filename);

        Path destDir = base.resolve("launcher-" + destID);

        String newFilename = filename;

        Path destFile = destDir.resolve(newFilename);

        try {

            if (!Files.exists(sourceFile)) {
                throw new IOException(
                        "Launcher file not found: " + sourceFile);
            }

            backup();

            List<String> sourceItems
                    = config.getLauncherItems(sourceID);

            List<String> destItems
                    = config.getLauncherItems(destID);

            if (!sourceItems.remove(filename)) {
                throw new IOException("Shortcut not found in source.");
            }

            Files.createDirectories(destDir);

            // Avoid overwriting an existing desktop file.
            if (Files.exists(destFile)) {
                newFilename
                        = UUID.randomUUID() + ".desktop";

                destFile = destDir.resolve(newFilename);
            }

            Files.copy(sourceFile, destFile);

            destItems.add(newFilename);

            boolean destinationSaved = false;

            try {

                writer.saveArray(destID, destItems);
                destinationSaved = true;

                writer.saveArray(sourceID, sourceItems);

            } catch (Exception ex) {

                if (destinationSaved) {
                    writer.saveArray(destID,
                            config.getLauncherItems(destID).stream()
                                    .filter(new PredicateImpl(newFilename))
                                    .collect(java.util.stream.Collectors.toList()));
                }

                Files.deleteIfExists(destFile);

                throw ex;
            }

            Files.deleteIfExists(sourceFile);

            loadItems(true);
            loadItems(false);

        } catch (Exception ex) {
            error(ex);
        }
    }

    // Reorder individual shortcuts.
    private void reorder(boolean sideA, int direction) {

        JList<Item> list = sideA ? listA : listB;

        int index = list.getSelectedIndex();

        if (index < 0) {
            return;
        }

        int next = index + direction;

        DefaultListModel<Item> model
                = sideA ? modelA : modelB;

        if (next < 0 || next >= model.size()) {
            return;
        }

        int launcher = (Integer) (sideA ? launcherA : launcherB).getSelectedItem();

        try {

            backup();

            List<String> items
                    = config.getLauncherItems(launcher);

            Collections.swap(items, index, next);

            writer.saveArray(launcher, items);

            loadItems(sideA);

            list.setSelectedIndex(next);

        } catch (Exception ex) {
            error(ex);
        }
    }

    private void refresh() {
        loadPanels();
    }

    private void error(Exception ex) {

        JOptionPane.showMessageDialog(
                this,
                ex.getMessage(),
                "XFCE Manager Error",
                JOptionPane.ERROR_MESSAGE
        );
    }

    private class LauncherTransferHandler extends TransferHandler {

        private final boolean destinationA;

        LauncherTransferHandler(boolean destinationA) {
            this.destinationA = destinationA;
        }

        @Override
        public int getSourceActions(JComponent component) {
            return MOVE;
        }

        @Override
        protected Transferable createTransferable(JComponent component) {

            JList<Item> list = destinationA ? listA : listB;

            Item selected = list.getSelectedValue();

            if (selected == null) {
                return null;
            }

            int launcherID = (Integer) (destinationA ? launcherA : launcherB).getSelectedItem();

            String data = launcherID + "\n" + selected.filename;

            return new StringSelection(data);
        }

        @Override
        public boolean canImport(TransferSupport support) {

            return support.isDrop()
                    && support.isDataFlavorSupported(DataFlavor.stringFlavor);
        }

        @Override
        public boolean importData(TransferSupport support) {

            if (!canImport(support)) {
                return false;
            }

            try {

                String data = (String) support.getTransferable()
                        .getTransferData(DataFlavor.stringFlavor);

                String[] parts = data.split("\n", 2);

                if (parts.length != 2) {
                    return false;
                }

                int sourceID = Integer.parseInt(parts[0]);
                String filename = parts[1];

                int destinationID = (Integer) (destinationA ? launcherA : launcherB).getSelectedItem();

                if (sourceID == destinationID) {
                    return false;
                }

                moveItem(sourceID, destinationID, filename);

                return true;

            } catch (Exception ex) {
                error(ex);
                return false;
            }
        }
    }

    private static class Item {

        String filename;
        String name;

        Item(String filename, String name) {
            this.filename = filename;
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {
            new XFCELauncherManager().setVisible(true);
        });
    }

    private static class PredicateImpl implements Predicate<String> {

        private final String newFilename;

        public PredicateImpl(String newFilename) {
            this.newFilename = newFilename;
        }

        @Override
        public boolean test(String s) {
            return !s.equals(newFilename);
        }
    }
}

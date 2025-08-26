package org.example;

import javax.swing.*;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DragSource;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.IOException;
import java.io.Serializable;
import java.time.Instant;
import java.time.Period;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;

public class App {

    public App() {
        setup();
    }

    public static class Player implements Serializable {
        public String name;
        public boolean duplicate;
        public boolean captain = false;
        public boolean goalkeeper = false;

        public static class Injury implements Serializable {
            public String description;
            public Date estimatedReturn;

            public Injury(String description, Date estimatedReturn) {
                this.description = description;
                this.estimatedReturn = estimatedReturn;
            }
        }
        public Injury injury = null;

        public Player(String name) {
            this.name = name;
        }

        public Player(String name, boolean captain, boolean goalkeeper) {
            this.name = name;
            this.captain = captain;
            this.goalkeeper = goalkeeper;
        }

        public void setInjured(String description, Date estimatedReturn) {
            this.injury = new Injury(description, estimatedReturn);
        }

        public void setHealthy() {
            this.injury = null;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj)
                return true;
            if (obj == null)
                return false;
            if (getClass() != obj.getClass())
                return false;
            Player other = (Player) obj;
            return this.name.compareTo(other.name) == 0;
        }
    }

    private class PlayerListRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList list, Object value, int index,
                boolean isSelected, boolean cellHasFocus) {
            Component c = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            setFont(Font.getFont("DejaVu Sans"));
            if (value instanceof Player) {
                Player nextUser = (Player) value;
                setText(nextUser.name);
                if (nextUser.injury != null) {
                    setForeground(Color.RED);
                    setText(getText() + " \u271D");
                }
                if (nextUser.captain) {
                    setText(getText() + " \u00A9");
                }
                if (nextUser.goalkeeper) {
                    setText(getText() + " \u270B");
                }
            }
            return c;
        }
    }

    public class PlayerListDataListener implements ListDataListener {

        int threshold;
        BiFunction<Integer, Integer, Boolean> comparisonFunction;

        public PlayerListDataListener(int threshold, BiFunction<Integer, Integer, Boolean> comparisonFunction) {
            this.threshold = threshold;
            this.comparisonFunction = comparisonFunction;
        }

        @Override
        public void intervalAdded(ListDataEvent e) {
            checkCapacity(e);
        }

        @Override
        public void intervalRemoved(ListDataEvent e) {
            checkCapacity(e);
        }

        @Override
        public void contentsChanged(ListDataEvent e) {
            checkCapacity(e);
        }

        private void checkCapacity(ListDataEvent e) {
            int capacity = ((DefaultListModel) e.getSource()).size();
            for (JList list : lists) {
                if (list.getModel() == (DefaultListModel) e.getSource()) {
                    JScrollPane scrollPane = ((JScrollPane) (list.getParent().getParent()));
                    Component header = scrollPane.getColumnHeader().getComponents()[0];
                    header.setForeground(comparisonFunction.apply(capacity, threshold) ? Color.BLACK : Color.RED);
                    scrollPane.setColumnHeaderView(header);
                }
            }
        }
    };

    private class ListTransferHandler extends TransferHandler {
        protected final DataFlavor localObjectFlavor;
        private int index = -1;
        private boolean removeDuplicates = false;

        public ListTransferHandler() {
            super();

            localObjectFlavor = new DataFlavor(Player.class, "Array of items");
        }

        public boolean canImport(TransferHandler.TransferSupport info) {
            return info.isDrop() && info.isDataFlavorSupported(localObjectFlavor);
        }

        protected Transferable createTransferable(JComponent c) {
            JList<Player> source = (JList<Player>) c;
            c.getRootPane().getGlassPane().setVisible(true);

            index = source.getSelectedIndex();
            Player transferedObjects = source.getSelectedValue();

            return new Transferable() {
                @Override
                public DataFlavor[] getTransferDataFlavors() {
                    return new DataFlavor[] { localObjectFlavor };
                }

                @Override
                public boolean isDataFlavorSupported(DataFlavor flavor) {
                    return Objects.equals(localObjectFlavor, flavor);
                }

                @Override
                public Object getTransferData(DataFlavor flavor)
                        throws UnsupportedFlavorException, IOException {
                    if (isDataFlavorSupported(flavor)) {
                        return transferedObjects;
                    } else {
                        throw new UnsupportedFlavorException(flavor);
                    }
                }
            };
        }

        public int getSourceActions(JComponent c) {
            Component glassPane = c.getRootPane().getGlassPane();
            glassPane.setCursor(DragSource.DefaultMoveDrop);
            return MOVE;
        }

        @Override
        public boolean importData(TransferSupport info) {
            TransferHandler.DropLocation tdl = info.getDropLocation();
            if (!canImport(info) || !(tdl instanceof JList.DropLocation)) {
                return false;
            }

            JList.DropLocation dl = (JList.DropLocation) tdl;
            JList target = (JList) info.getComponent();
            DefaultListModel<Player> listModel = (DefaultListModel<Player>) target.getModel();

            JList correspondingList;
            DefaultListModel<Player> correspondingListModel = null;
            String grade = target.getName().substring(0, 1);
            if (target.getName().contains("Starting")) {
                correspondingList = lists.stream()
                        .filter((JList<Player> l) -> l.getName().compareTo(grade + " Bench") == 0).findFirst()
                        .orElseThrow();
                correspondingListModel = (DefaultListModel<Player>) correspondingList.getModel();
            } else if (target.getName().contains("Bench")) {
                correspondingList = lists.stream()
                        .filter((JList<Player> l) -> l.getName().compareTo(grade + " Starting") == 0).findFirst()
                        .orElseThrow();
                correspondingListModel = (DefaultListModel<Player>) correspondingList.getModel();
            } else {
                // Dropping on Non-Playing, clear from other lists
                removeDuplicates = true;
            }

            try {
                Player value = (Player) info.getTransferable().getTransferData(localObjectFlavor);
                if (listModel.contains(value)) {
                    return false;
                } else if (correspondingListModel != null && correspondingListModel.contains(value)
                        && correspondingListModel != selectedPlayerList.getModel()) {
                    return false;
                }

                listModel.add(dl.getIndex(), value);
                return true;

            } catch (UnsupportedFlavorException | IOException e) {
                // TODO Auto-generated catch block
                e.printStackTrace();
            }
            return false;

            // int max = listModel.getSize();
            // int index = dl.getIndex();
            // index = index < 0 ? max : index; // If it is out of range, it is appended to
            // the end
            // index = Math.min(index, max);

            // addIndex = index;

            // try {
            // Object[] values = (Object[])
            // info.getTransferable().getTransferData(localObjectFlavor);
            // for (int i = 0; i < values.length; i++) {
            // int idx = index++;
            // ;
            // target.addSelectionInterval(idx, idx);
            // }
            // addCount = values.length;
            // return true;
            // } catch (UnsupportedFlavorException | IOException ex) {
            // ex.printStackTrace();
            // }

            // return false;
        }

        @Override
        protected void exportDone(JComponent c, Transferable data, int action) {
            c.getRootPane().getGlassPane().setVisible(false);
            try {
                cleanup(c, action == MOVE, (Player) data.getTransferData(localObjectFlavor));
            } catch (UnsupportedFlavorException | IOException e) {
                // TODO Auto-generated catch block
                e.printStackTrace();
            }
        }

        private void cleanup(JComponent c, boolean remove, Player transferredPlayer) {
            if (remove && index != -1) {
                // if (addCount > 0) {
                // //
                // https://github.com/aterai/java-swing-tips/blob/master/DragSelectDropReordering/src/java/example/MainPanel.java
                // for (int i = 0; i < indices.length; i++) {
                // if (indices[i] >= addIndex) {
                // indices[i] += addCount;
                // }
                // }
                // }
                JList source = (JList) c;
                DefaultListModel model = (DefaultListModel) source.getModel();
                model.remove(index);

            }
            if (removeDuplicates) {
                for (JList<Player> list : lists.subList(0, 6)) {
                    DefaultListModel<Player> model = (DefaultListModel<Player>) list.getModel();
                    if (model.contains(transferredPlayer)) {
                        model.removeElement(transferredPlayer);
                    }
                }
            }

            index = -1;
            removeDuplicates = false;
        }
    }

    Player selectedPlayer = null;
    JList<Player> selectedPlayerList = null;

    JButton substituteButton = new JButton("Add as Sub");
    JButton removeButton = new JButton("Remove Duplicate");
    JButton injuredButton = new JButton("Injured");
    JButton healthyButton = new JButton("Healthy");
    JButton resetButton = new JButton("Reset");

    DefaultListModel<Player> aListModel = new DefaultListModel<>();
    DefaultListModel<Player> bListModel = new DefaultListModel<>();
    DefaultListModel<Player> cListModel = new DefaultListModel<>();
    DefaultListModel<Player> aSubsListModel = new DefaultListModel<>();
    DefaultListModel<Player> bSubsListModel = new DefaultListModel<>();
    DefaultListModel<Player> cSubsListModel = new DefaultListModel<>();
    DefaultListModel<Player> uaListModel = new DefaultListModel<>();

    JList<Player> aList = new JList<Player>(aListModel);
    JList<Player> bList = new JList<Player>(bListModel);
    JList<Player> cList = new JList<Player>(cListModel);
    JList<Player> aSubsList = new JList<Player>(aSubsListModel);
    JList<Player> bSubsList = new JList<Player>(bSubsListModel);
    JList<Player> cSubsList = new JList<Player>(cSubsListModel);
    JList<Player> nonPlayingList = new JList<Player>(uaListModel);

    JScrollPane aPane = new JScrollPane(aList);
    JScrollPane bPane = new JScrollPane(bList);
    JScrollPane cPane = new JScrollPane(cList);
    JScrollPane aSubsPane = new JScrollPane(aSubsList);
    JScrollPane bSubsPane = new JScrollPane(bSubsList);
    JScrollPane cSubsPane = new JScrollPane(cSubsList);
    JScrollPane nonPlayingPane = new JScrollPane(nonPlayingList);

    List<JList<Player>> lists = new ArrayList<JList<Player>>(
            Arrays.asList(aList, bList, cList, aSubsList, bSubsList, cSubsList, nonPlayingList));

    JDialog injuryDialog = new JDialog();
    JPanel injuryPanel = new JPanel();
    JTextField injuryDesc = new JTextField(10);
    JTextField injuryTime = new JTextField(10);

    private void setup() {
        aListModel.addAll(new ArrayList<Player>(Arrays.asList(
                new Player("Sallie Guerrero"),
                new Player("Bill Randall"),
                new Player("Christian Holder", true, false),
                new Player("Malika Gibbs"),
                new Player("Kitty Dunlap", false, true),
                new Player("Alexander Cunningham"),
                new Player("Anna Fuentes"),
                new Player("Conor Cortez"),
                new Player("Ismael Moss"),
                new Player("Frankie Rice"),
                new Player("Sebastian Isa"))));

        bListModel.addAll(new ArrayList<Player>(Arrays.asList(
                new Player("Shannon Garner"),
                new Player("Blaine Garrison"),
                new Player("Billie Melendez"),
                new Player("Rhea Wilcox"),
                new Player("Peggy Wilkins"),
                new Player("Roisin Marsh"),
                new Player("Marina Wiggins", true, true),
                new Player("Thea Winters"),
                new Player("Preston Lynn"),
                new Player("Linda Ward"),
                new Player("Alex Seiboth"))));

        cListModel.addAll(new ArrayList<Player>(Arrays.asList(
                new Player("Garfield Conway"),
                new Player("Joan Miranda"),
                new Player("Bessie Gill"),
                new Player("Melissa Ryan"),
                new Player("Cleo Ochoa"),
                new Player("Kyan Green"),
                new Player("Evelyn Ponce", true, false),
                new Player("Mckenzie Hunter"),
                new Player("Wilson Solomon"),
                new Player("Leyton Gilmore", false, true),
                new Player("Jack Kinnear"))));

        uaListModel.addAll(new ArrayList<Player>(Arrays.asList(
                new Player("Ülle Kirk"),
                new Player("Carry Ambrogi"),
                new Player("Leevi Higgins", false, true),
                new Player("Nabu Gupta"),
                new Player("Albrecht Favero"))));

        nonPlayingList.setVisibleRowCount(16);
        aList.setVisibleRowCount(11);
        bList.setVisibleRowCount(11);
        cList.setVisibleRowCount(11);
        aSubsList.setVisibleRowCount(5);
        bSubsList.setVisibleRowCount(5);
        cSubsList.setVisibleRowCount(5);
        nonPlayingList.setName("Non-Playing");
        aList.setName("A Starting");
        bList.setName("B Starting");
        cList.setName("C Starting");
        aSubsList.setName("A Bench");
        bSubsList.setName("B Bench");
        cSubsList.setName("C Bench");
        aPane.setColumnHeaderView(new JLabel("First Team"));
        bPane.setColumnHeaderView(new JLabel("Reserves"));
        cPane.setColumnHeaderView(new JLabel("C Grade"));
        aSubsPane.setColumnHeaderView(new JLabel("First Team Subs"));
        bSubsPane.setColumnHeaderView(new JLabel("Reserves Subs"));
        cSubsPane.setColumnHeaderView(new JLabel("C Grade Subs"));
        nonPlayingPane.setColumnHeaderView(new JLabel("Non-Playing"));

        ListTransferHandler transferHandler = new ListTransferHandler();

        ListSelectionListener selectionListener = new ListSelectionListener() {
            public void valueChanged(ListSelectionEvent e) {
                if (!e.getValueIsAdjusting()) {
                    handlePlayerSelected(e);
                }
            }
        };

        PlayerListDataListener playingDataListener = new PlayerListDataListener(11,
                (capacity, threshold) -> capacity == threshold);
        PlayerListDataListener substitutesDataListener = new PlayerListDataListener(6,
                (capacity, threshold) -> capacity <= threshold);

        for (int i = 0; i < lists.size(); i++) {
            JList<Player> list = lists.get(i);
            list.addListSelectionListener(selectionListener);
            if (i < 3) {
                list.getModel().addListDataListener(playingDataListener);
            }
            if (i < 6) {
                list.getModel().addListDataListener(substitutesDataListener);
            }
            list.setTransferHandler(transferHandler);
            list.setDragEnabled(true);
            list.setDropMode(DropMode.INSERT);
            list.setCellRenderer(new PlayerListRenderer());
            list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            list.setPrototypeCellValue(new Player("Alexander Cunningham  "));
        }

        substituteButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                handleAddAsSub();
            }
        });

        removeButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                handleRemoveDuplicate();
            }
        });

        injuredButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                injuryDialog.setVisible(true);
            }
        });

        healthyButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                handleHealthy();
            }
        });

        resetButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                handleReset();
            }
        });

        injuryDialog.setSize(350, 150);
        
        JPanel desSubpanel = new JPanel(new FlowLayout());
        JPanel timeSubpanel = new JPanel(new FlowLayout());
        desSubpanel.add(new JLabel("Injury Description:"));
        desSubpanel.add(injuryDesc);
        timeSubpanel.add(new JLabel("Estimated Return:"));
        timeSubpanel.add(injuryTime);
        JButton okButton = new JButton("Confirm");
        okButton.addActionListener(e -> handleInjury());
        injuryPanel.add(desSubpanel);
        injuryPanel.add(timeSubpanel);
        injuryPanel.add(okButton);
        injuryDialog.add(injuryPanel);
    }

    private void handleAddAsSub() {
        int currentListIndex = -1;

        for (int i = 0; i < lists.size(); i++) {
            if (lists.get(i).getSelectedValue() != null) {
                currentListIndex = i;
            }
        }

        if (currentListIndex == 1 || currentListIndex == 2) {
            DefaultListModel<Player> intoList = ((DefaultListModel<Player>) lists.get(currentListIndex + 2).getModel());
            if (!intoList.contains(selectedPlayer)) {
                Player dupe = new Player(selectedPlayer.name);
                dupe.duplicate = true;
                intoList.addElement(dupe);
            }
        }
    }

    private void handleRemoveDuplicate() {
        if (selectedPlayer != null && selectedPlayer.duplicate) {
            ((DefaultListModel) this.selectedPlayerList.getModel()).removeElement(selectedPlayer);
            this.selectedPlayerList.clearSelection();
            this.selectedPlayer = null;
        }

    }

    private void handleInjury() {
        String injuryTimeString = injuryTime.getText();
        Date returnDate;
        try {
            // Handle return as hardcoded datetime
            returnDate = Date.from(Instant.parse(injuryTimeString));
        } catch (DateTimeParseException e) {
            // Handle return as duration from now
            if (!injuryTimeString.startsWith("P")){
                injuryTimeString = "P"+injuryTimeString;
            }
            returnDate = Date.from(Instant.now().plus(Period.parse(injuryTimeString)));
        }
        selectedPlayer.setInjured(injuryDesc.getText(), returnDate);
        ((DefaultListModel<Player>) this.selectedPlayerList.getModel()).removeElement(selectedPlayer);
        uaListModel.addElement((Player) selectedPlayer);
        injuryDialog.setVisible(false);
        injuryDesc.setText("");
        injuryTime.setText("");
    }

    private void handleHealthy() {
        this.selectedPlayer.injury = null;

        ((DefaultListModel<Player>) cList.getModel()).addElement(selectedPlayer);
        ((DefaultListModel<Player>) nonPlayingList.getModel()).removeElement(selectedPlayer);
    }

    private void handleReset() {
        for (JList<Player> list : lists) {
            DefaultListModel<Player> listModel = (DefaultListModel<Player>) list.getModel();
            Enumeration<Player> players = listModel.elements();
            List<Player> retain = new ArrayList<>();
            while (players.hasMoreElements()) {
                Player player = players.nextElement();
                if (!player.duplicate) {
                    retain.add(player);
                }
            }
            listModel.clear();
            listModel.addAll(retain);
        }
    }

    private void handlePlayerSelected(ListSelectionEvent e) {
        JList<Player> sourceList = (JList<Player>) e.getSource();
        if (!sourceList.isSelectionEmpty()) { // Only clear other lists if the source list has a selection
            for (JList<Player> list : lists) {
                if (list != sourceList) {
                    list.clearSelection();
                }
            }
            this.selectedPlayer = (Player) sourceList.getSelectedValue();
            this.selectedPlayerList = sourceList;
        }
    }

    public static void main(String[] args) {
        System.out.println("Started application");
        // Create a JFrame (main window)
        App app = new App();

        JFrame frame = new JFrame("Hello Swing");

        JPanel panel = new JPanel(new BorderLayout());

        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(800, 400);

        JPanel buttonsPanel = new JPanel(new FlowLayout());
        buttonsPanel.add(app.substituteButton);
        buttonsPanel.add(app.removeButton);
        buttonsPanel.add(app.injuredButton);
        buttonsPanel.add(app.healthyButton);
        buttonsPanel.add(app.resetButton);

        panel.add(buttonsPanel, BorderLayout.SOUTH);

        JPanel startPanel = new JPanel(new FlowLayout());
        startPanel.add(app.aPane);
        startPanel.add(app.bPane);
        startPanel.add(app.cPane);

        JPanel subsPanel = new JPanel(new FlowLayout());
        subsPanel.add(app.aSubsPane);
        subsPanel.add(app.bSubsPane);
        subsPanel.add(app.cSubsPane);

        JPanel playingPanel = new JPanel();
        playingPanel.setLayout(new BoxLayout(playingPanel, BoxLayout.Y_AXIS));
        playingPanel.add(startPanel);
        playingPanel.add(subsPanel);

        JPanel selectionsPanel = new JPanel(new BorderLayout());
        selectionsPanel.add(new JPanel(), BorderLayout.NORTH);
        selectionsPanel.add(playingPanel, BorderLayout.CENTER);
        selectionsPanel.add(app.nonPlayingPane, BorderLayout.EAST);

        panel.add(selectionsPanel, BorderLayout.CENTER);

        frame.add(panel);

        // Make the frame visible
        frame.setVisible(true);

        System.out.println("Open http://localhost:6080 to access via Fluxbox");
    }
}

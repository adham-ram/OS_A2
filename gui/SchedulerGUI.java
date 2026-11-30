package gui;

import algorithms.ACSScheduler;
import algorithms.SRTFScheduler;
import models.Process;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class SchedulerGUI extends JFrame {

    private static final Color NAVY = new Color(0x1F2A44);
    private static final Color ACCENT = new Color(0x2F6FED);
    private static final Color BG = new Color(0xF4F6FA);
    private static final Color CS_COLOR = new Color(0x9AA5B1);
    private static final Color IDLE_COLOR = new Color(0xE5E7EB);
    private static final Color[] PALETTE = {
            new Color(0x4C78A8), new Color(0xF58518), new Color(0x54A24B), new Color(0xE45756),
            new Color(0x72B7B2), new Color(0xB279A2), new Color(0xEECA3B), new Color(0x9D755D)
    };

    private static final class Row {
        final String name;
        final int arrival, burst, priority;

        Row(String name, int arrival, int burst, int priority) {
            this.name = name;
            this.arrival = arrival;
            this.burst = burst;
            this.priority = priority;
        }
    }

    private final DefaultTableModel inputModel = new DefaultTableModel(
            new String[] { "Process", "Arrival", "Burst", "Priority" }, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return c != 0;
        }
    };
    private final JTable inputTable = new JTable(inputModel);

    private final JComboBox<String> algoBox = new JComboBox<>(new String[] { "ACS", "SRTF" });
    private final JSpinner quantumSpinner = new JSpinner(new SpinnerNumberModel(3, 1, 100, 1));
    private final JSpinner csSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 100, 1));

    private final GanttPanel gantt = new GanttPanel();
    private final DefaultTableModel resultModel = new DefaultTableModel(
            new String[] { "Process", "Arrival", "Burst", "Start", "Finish", "Turnaround", "Waiting", "Response" }, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    private final JTable resultTable = new JTable(resultModel);
    private final JTextArea logArea = new JTextArea();
    private final JLabel avgWT = statLabel(), avgTAT = statLabel(), avgRT = statLabel();
    private final JTabbedPane tabs = new JTabbedPane();

    public static void launch() {
        try {
            UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeLater(() -> new SchedulerGUI().setVisible(true));
    }

    public SchedulerGUI() {
        super("Adaptive Container Scheduler Simulator");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        getContentPane().setBackground(BG);

        add(buildHeader(), BorderLayout.NORTH);
        add(buildSidebar(), BorderLayout.WEST);
        add(buildOutputTabs(), BorderLayout.CENTER);

        algoBox.addActionListener(e -> quantumSpinner.setEnabled(algoBox.getSelectedIndex() == 0));
        loadTestCase(new int[][] { { 0, 4, 2 }, { 1, 7, 3 }, { 3, 2, 1 } }, 3, 0);

        setSize(1180, 740);
        setMinimumSize(new Dimension(980, 620));
        setLocationRelativeTo(null);
    }

    // ---------------------------------------------------------------- layout

    private JPanel buildHeader() {
        JPanel h = new JPanel(new GridLayout(2, 1));
        h.setBackground(NAVY);
        h.setBorder(new EmptyBorder(12, 18, 12, 18));
        JLabel title = new JLabel("Adaptive Container Scheduler Simulator");
        title.setFont(new Font("Segoe UI", Font.BOLD, 22));
        title.setForeground(Color.WHITE);
        JLabel sub = new JLabel("CS241 Operating Systems  |  Assignment 2: Cloud-Cluster CPU Scheduling");
        sub.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        sub.setForeground(new Color(0xB8C2D9));
        h.add(title);
        h.add(sub);
        return h;
    }

    private JPanel buildSidebar() {
        JPanel side = new JPanel(new BorderLayout(0, 10));
        side.setBackground(BG);
        side.setBorder(new EmptyBorder(12, 12, 12, 6));
        side.setPreferredSize(new Dimension(370, 0));

        JPanel cfg = new JPanel(new GridLayout(3, 2, 8, 8));
        cfg.setOpaque(false);
        cfg.add(new JLabel("Algorithm"));
        cfg.add(algoBox);
        cfg.add(new JLabel("Time quantum (Q)"));
        cfg.add(quantumSpinner);
        cfg.add(new JLabel("Context switch (CS)"));
        cfg.add(csSpinner);

        JButton tc1 = new JButton("Test Case 1");
        JButton tc2 = new JButton("Test Case 2");
        tc1.addActionListener(e -> loadTestCase(new int[][] { { 0, 4, 2 }, { 1, 7, 3 }, { 3, 2, 1 } }, 3, 0));
        tc2.addActionListener(e -> loadTestCase(new int[][] { { 0, 5, 4 }, { 1, 6, 2 }, { 4, 4, 3 } }, 3, 1));
        JPanel presets = new JPanel(new GridLayout(1, 2, 8, 0));
        presets.setOpaque(false);
        presets.add(tc1);
        presets.add(tc2);

        JPanel north = new JPanel(new GridLayout(0, 1, 0, 10));
        north.setOpaque(false);
        north.add(titled(cfg, "Configuration"));
        north.add(titled(presets, "Load assignment test case"));
        side.add(north, BorderLayout.NORTH);

        inputTable.setRowHeight(26);
        centerCells(inputTable);
        inputTable.getTableHeader().setFont(inputTable.getTableHeader().getFont().deriveFont(Font.BOLD));
        JButton add = new JButton("Add");
        JButton remove = new JButton("Remove");
        JButton clear = new JButton("Clear");
        add.addActionListener(e -> {
            inputModel.addRow(new Object[] { "", 0, 1, 1 });
            renumber();
        });
        remove.addActionListener(e -> {
            int[] sel = inputTable.getSelectedRows();
            for (int i = sel.length - 1; i >= 0; i--)
                inputModel.removeRow(sel[i]);
            renumber();
        });
        clear.addActionListener(e -> inputModel.setRowCount(0));
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        btns.setOpaque(false);
        btns.add(add);
        btns.add(remove);
        btns.add(clear);
        JPanel procPanel = new JPanel(new BorderLayout());
        procPanel.setOpaque(false);
        procPanel.add(new JScrollPane(inputTable), BorderLayout.CENTER);
        procPanel.add(btns, BorderLayout.SOUTH);
        side.add(titled(procPanel, "Processes (priority is used by ACS only)"), BorderLayout.CENTER);

        JButton run = new JButton("Run Simulation");
        run.setFont(new Font("Segoe UI", Font.BOLD, 15));
        run.setBackground(ACCENT);
        run.setForeground(Color.WHITE);
        run.setFocusPainted(false);
        run.setPreferredSize(new Dimension(0, 44));
        run.addActionListener(e -> runSimulation());
        side.add(run, BorderLayout.SOUTH);
        return side;
    }

    private JComponent buildOutputTabs() {
        // Results tab
        resultTable.setRowHeight(28);
        centerCells(resultTable);
        resultTable.getTableHeader().setFont(resultTable.getTableHeader().getFont().deriveFont(Font.BOLD));
        JPanel stats = new JPanel(new GridLayout(1, 3, 12, 0));
        stats.setBorder(new EmptyBorder(10, 10, 10, 10));
        stats.add(avgWT);
        stats.add(avgTAT);
        stats.add(avgRT);
        clearStats();
        JPanel results = new JPanel(new BorderLayout());
        results.add(new JScrollPane(resultTable), BorderLayout.CENTER);
        results.add(stats, BorderLayout.SOUTH);

        // Log tab
        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        logArea.setBorder(new EmptyBorder(8, 8, 8, 8));

        tabs.addTab("Gantt Chart", new JScrollPane(gantt));
        tabs.addTab("Results", results);
        tabs.addTab("Time-Step Matrix / Log", new JScrollPane(logArea));

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setBorder(new EmptyBorder(12, 6, 12, 12));
        wrap.setOpaque(false);
        wrap.add(tabs);
        return wrap;
    }

    // --------------------------------------------------------------- actions

    private void runSimulation() {
        if (inputTable.isEditing())
            inputTable.getCellEditor().stopCellEditing();
        List<Row> rows = readInput();
        if (rows == null)
            return;

        int q = (Integer) quantumSpinner.getValue();
        int cs = (Integer) csSpinner.getValue();
        boolean acs = algoBox.getSelectedIndex() == 0;

        List<Process> ps = new ArrayList<>();
        for (Row r : rows)
            ps.add(new Process(r.name, r.arrival, r.burst, r.priority));

        PrintStream old = System.out;
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        System.setOut(new PrintStream(buf, true, StandardCharsets.UTF_8)); // capture the matrix as UTF-8
        List<Process> finished;
        List<ACSScheduler.Segment> timeline;
        try {
            if (acs) {
                ACSScheduler s = new ACSScheduler(ps, q, cs);
                s.run();
                finished = ps;
                timeline = s.getTimeline();
            } else {
                finished = SRTFScheduler.schedule(ps, cs);
                timeline = replaySRTF(rows, cs);
            }
        } catch (Exception ex) {
            System.setOut(old);
            error("Simulation failed: " + ex);
            return;
        }
        System.setOut(old);

        logArea.setText(buf.toString(StandardCharsets.UTF_8));
        logArea.setCaretPosition(0);

        List<String> order = new ArrayList<>();
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < rows.size(); i++) {
            order.add(rows.get(i).name);
            index.put(rows.get(i).name, i);
        }
        List<Process> sorted = new ArrayList<>(finished);
        sorted.sort(Comparator.comparingInt((Process p) -> index.get(p.getName())));

        fillResults(sorted);
        gantt.setData(timeline, order);
        tabs.setSelectedIndex(0);
    }

    private void fillResults(List<Process> list) {
        resultModel.setRowCount(0);
        double wt = 0, tat = 0, rt = 0;
        for (Process p : list) {
            int t = p.getFinishTime() - p.getArrival();
            int w = t - p.getBurst();
            int r = p.getStartTime() - p.getArrival();
            wt += w;
            tat += t;
            rt += r;
            resultModel.addRow(new Object[] { p.getName(), p.getArrival(), p.getBurst(),
                    p.getStartTime(), p.getFinishTime(), t, w, r });
        }
        int n = Math.max(1, list.size());
        avgWT.setText(String.format("Avg Waiting: %.2f", wt / n));
        avgTAT.setText(String.format("Avg Turnaround: %.2f", tat / n));
        avgRT.setText(String.format("Avg Response: %.2f", rt / n));
    }

    private List<Row> readInput() {
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < inputModel.getRowCount(); r++) {
            try {
                String name = inputModel.getValueAt(r, 0).toString();
                int a = Integer.parseInt(inputModel.getValueAt(r, 1).toString().trim());
                int b = Integer.parseInt(inputModel.getValueAt(r, 2).toString().trim());
                int p = Integer.parseInt(inputModel.getValueAt(r, 3).toString().trim());
                if (a < 0 || b < 1)
                    throw new NumberFormatException();
                rows.add(new Row(name, a, b, p));
            } catch (Exception e) {
                error("Row " + (r + 1) + " is invalid.\nArrival must be >= 0, burst >= 1, priority an integer.");
                return null;
            }
        }
        if (rows.isEmpty()) {
            error("Add at least one process.");
            return null;
        }
        return rows;
    }

    private void loadTestCase(int[][] data, int q, int cs) {
        inputModel.setRowCount(0);
        for (int[] r : data)
            inputModel.addRow(new Object[] { "", r[0], r[1], r[2] });
        renumber();
        quantumSpinner.setValue(q);
        csSpinner.setValue(cs);
    }

    private void renumber() {
        for (int i = 0; i < inputModel.getRowCount(); i++)
            inputModel.setValueAt("P" + (i + 1), i, 0);
    }

    private void error(String msg) {
        JOptionPane.showMessageDialog(this, msg, "Input error", JOptionPane.WARNING_MESSAGE);
    }

    // ------------------------------------------------- Gantt data for SRTF
    // Drawing only: replays SRTF with the team's rules (least remaining, ties ->
    // earliest
    // arrival, CS on every switch, none at the first dispatch). The numbers in the
    // results
    // table come from SRTFScheduler itself, not from this replay.
    private List<ACSScheduler.Segment> replaySRTF(List<Row> rows, int cs) {
        int n = rows.size();
        int[] rem = new int[n];
        for (int i = 0; i < n; i++)
            rem[i] = rows.get(i).burst;
        List<ACSScheduler.Segment> out = new ArrayList<>();
        int time = 0, done = 0, last = -1;
        while (done < n) {
            int pick = -1;
            for (int i = 0; i < n; i++) {
                if (rem[i] > 0 && rows.get(i).arrival <= time) {
                    if (pick == -1 || rem[i] < rem[pick]
                            || (rem[i] == rem[pick] && rows.get(i).arrival < rows.get(pick).arrival))
                        pick = i;
                }
            }
            if (pick == -1) {
                addMerged(out, "IDLE", time, time + 1);
                time++;
                last = -1;
                continue;
            }
            if (last != -1 && last != pick && cs > 0) {
                out.add(new ACSScheduler.Segment("CS", time, time + cs));
                time += cs;
            }
            addMerged(out, rows.get(pick).name, time, time + 1);
            rem[pick]--;
            time++;
            if (rem[pick] == 0)
                done++;
            last = pick;
        }
        return out;
    }

    private static void addMerged(List<ACSScheduler.Segment> list, String label, int start, int end) {
        if (!list.isEmpty()) {
            ACSScheduler.Segment prev = list.get(list.size() - 1);
            if (prev.label.equals(label) && prev.end == start) {
                prev.end = end;
                return;
            }
        }
        list.add(new ACSScheduler.Segment(label, start, end));
    }

    // --------------------------------------------------------------- helpers

    private static JPanel titled(JComponent c, String title) {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(title), new EmptyBorder(4, 6, 6, 6)));
        p.add(c);
        return p;
    }

    private static void centerCells(JTable t) {
        DefaultTableCellRenderer r = new DefaultTableCellRenderer();
        r.setHorizontalAlignment(SwingConstants.CENTER);
        t.setDefaultRenderer(Object.class, r);
    }

    private static JLabel statLabel() {
        JLabel l = new JLabel("", SwingConstants.CENTER);
        l.setFont(new Font("Segoe UI", Font.BOLD, 15));
        l.setOpaque(true);
        l.setBackground(new Color(0xE8EEFC));
        l.setForeground(NAVY);
        l.setBorder(new EmptyBorder(10, 8, 10, 8));
        return l;
    }

    private void clearStats() {
        avgWT.setText("Avg Waiting: -");
        avgTAT.setText("Avg Turnaround: -");
        avgRT.setText("Avg Response: -");
    }

    // ----------------------------------------------------------- Gantt chart

    private static class GanttPanel extends JPanel {
        private static final int UNIT = 34, LEFT = 30, BAR_Y = 40, BAR_H = 56;
        private List<ACSScheduler.Segment> segs = new ArrayList<>();
        private final Map<String, Color> colors = new LinkedHashMap<>();

        GanttPanel() {
            setBackground(Color.WHITE);
        }

        void setData(List<ACSScheduler.Segment> s, List<String> order) {
            segs = s;
            colors.clear();
            int i = 0;
            for (String n : order)
                colors.put(n, PALETTE[i++ % PALETTE.length]);
            int end = segs.isEmpty() ? 0 : segs.get(segs.size() - 1).end;
            setPreferredSize(new Dimension(LEFT * 2 + end * UNIT, 200));
            revalidate();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(new Font("Segoe UI", Font.BOLD, 13));
            FontMetrics fm = g.getFontMetrics();

            if (segs.isEmpty()) {
                g.setColor(Color.GRAY);
                g.drawString("Run a simulation to see the Gantt chart.", 20, 30);
                return;
            }

            for (ACSScheduler.Segment s : segs) {
                int x = LEFT + s.start * UNIT, w = (s.end - s.start) * UNIT;
                boolean cs = s.label.equals("CS"), idle = s.label.equals("IDLE");
                g.setColor(cs ? CS_COLOR : idle ? IDLE_COLOR : colors.getOrDefault(s.label, ACCENT));
                g.fillRect(x, BAR_Y, w, BAR_H);
                g.setColor(Color.WHITE);
                g.drawRect(x, BAR_Y, w, BAR_H);

                if (fm.stringWidth(s.label) < w - 4) {
                    g.setColor(idle ? Color.DARK_GRAY : Color.WHITE);
                    g.drawString(s.label, x + (w - fm.stringWidth(s.label)) / 2,
                            BAR_Y + BAR_H / 2 + fm.getAscent() / 2 - 2);
                }
                g.setColor(Color.DARK_GRAY);
                String t = String.valueOf(s.start);
                g.drawString(t, x - fm.stringWidth(t) / 2, BAR_Y + BAR_H + 18);
            }
            ACSScheduler.Segment lastSeg = segs.get(segs.size() - 1);
            String endTxt = String.valueOf(lastSeg.end);
            g.drawString(endTxt, LEFT + lastSeg.end * UNIT - fm.stringWidth(endTxt) / 2, BAR_Y + BAR_H + 18);

            // legend
            int lx = LEFT, ly = BAR_Y + BAR_H + 50;
            Map<String, Color> legend = new LinkedHashMap<>(colors);
            legend.put("Context switch", CS_COLOR);
            legend.put("Idle", IDLE_COLOR);
            for (Map.Entry<String, Color> e : legend.entrySet()) {
                g.setColor(e.getValue());
                g.fillRect(lx, ly, 14, 14);
                g.setColor(Color.DARK_GRAY);
                g.drawString(e.getKey(), lx + 20, ly + 12);
                lx += 20 + fm.stringWidth(e.getKey()) + 22;
            }
        }
    }
}
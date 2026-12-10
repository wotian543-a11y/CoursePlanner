package courseplanner;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

final class PlannerFrame extends JFrame {
    private static final Color INK = new Color(30, 48, 71);
    private static final Color TEAL = new Color(0, 100, 94);
    private static final Color PAPER = new Color(241, 246, 247);
    private static final Color MUTED = new Color(83, 101, 117);
    private static final Object ALL_COURSES = new Object() {
        @Override public String toString() { return "全部课程"; }
    };
    private static final String ALL_STATES = "全部状态";

    private final TaskService service;
    private final JTextField keyword = new JTextField(14);
    private final JComboBox<Object> courseFilter = new JComboBox<>();
    private final JComboBox<Object> statusFilter = new JComboBox<>();
    private final TaskTableModel model = new TaskTableModel();
    private final JTable table = new JTable(model);
    private final JLabel todayLabel = new JLabel();
    private final JLabel counters = new JLabel();
    private final JLabel result = new JLabel(" ");
    private final JTextArea detail = new JTextArea(2, 40);
    private final JButton editButton = new JButton("编辑");
    private final JButton doneButton = new JButton("标记完成");
    private final JButton deleteButton = new JButton("删除");
    private final Timer dayWatcher;

    PlannerFrame(TaskService service, boolean demo) {
        super("课程作业与截止日期管理系统" + (demo ? "（演示）" : ""));
        this.service = service;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(890, 565));
        setSize(1000, 635);
        setLocationRelativeTo(null);
        setJMenuBar(buildMenu());
        setContentPane(buildContent(demo));
        installListeners();
        refreshCourses();
        refreshResults(null);
        dayWatcher = new Timer(30_000, event -> {
            if (!service.today().equals(model.today)) {
                refreshResults(selectedId());
            }
        });
        dayWatcher.start();
    }

    @Override
    public void dispose() {
        if (dayWatcher != null) {
            dayWatcher.stop();
        }
        super.dispose();
    }

    private JMenuBar buildMenu() {
        JMenuBar menuBar = new JMenuBar();
        JMenu tasks = new JMenu("作业管理");
        addMenuItem(tasks, "新建作业", () -> showEditor(null));
        addMenuItem(tasks, "编辑所选作业", this::editSelected);
        addMenuItem(tasks, "切换完成状态", this::toggleSelected);
        addMenuItem(tasks, "删除所选作业", this::deleteSelected);
        tasks.addSeparator();
        addMenuItem(tasks, "退出", this::dispose);
        JMenu view = new JMenu("视图");
        addMenuItem(view, "查找作业", () -> keyword.requestFocusInWindow());
        addMenuItem(view, "重置筛选", this::resetFilters);
        menuBar.add(tasks);
        menuBar.add(view);
        return menuBar;
    }

    private void addMenuItem(JMenu menu, String text, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(event -> action.run());
        menu.add(item);
    }

    private JPanel buildContent(boolean demo) {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(PAPER);
        root.add(buildHeader(demo), BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(14, 24, 16, 24));
        content.add(buildFilters(), BorderLayout.NORTH);
        configureTable();
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(212, 223, 229)));
        scroll.getViewport().setBackground(Color.WHITE);
        content.add(scroll, BorderLayout.CENTER);
        content.add(buildFooter(), BorderLayout.SOUTH);
        root.add(content, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildHeader(boolean demo) {
        JPanel header = new JPanel(new BorderLayout(20, 0));
        header.setBackground(INK);
        header.setBorder(BorderFactory.createEmptyBorder(22, 26, 21, 26));
        JPanel labels = new JPanel(new GridLayout(2, 1, 0, 5));
        labels.setOpaque(false);
        JLabel title = new JLabel("课程作业与截止日期管理");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 25f));
        title.setForeground(Color.WHITE);
        todayLabel.setForeground(new Color(190, 222, 229));
        todayLabel.setFont(todayLabel.getFont().deriveFont(13f));
        labels.add(title);
        JPanel todayRow = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        todayRow.setOpaque(false);
        todayRow.add(todayLabel);
        if (demo) {
            JLabel demoLabel = new JLabel("    演示清单");
            demoLabel.setForeground(new Color(190, 222, 229));
            todayRow.add(demoLabel);
        }
        labels.add(todayRow);
        header.add(labels, BorderLayout.WEST);
        counters.setForeground(Color.WHITE);
        counters.setFont(counters.getFont().deriveFont(Font.BOLD, 15f));
        header.add(counters, BorderLayout.EAST);
        return header;
    }

    private JPanel buildFilters() {
        JPanel filters = new JPanel(new BorderLayout());
        filters.setOpaque(false);
        JPanel fields = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        fields.setOpaque(false);
        fields.add(new JLabel("关键词"));
        keyword.setToolTipText("在课程名和作业名称中查找");
        fields.add(keyword);
        courseFilter.setPreferredSize(new Dimension(116, 30));
        courseFilter.setToolTipText("按课程筛选");
        fields.add(courseFilter);
        statusFilter.addItem(ALL_STATES);
        for (CourseTask.Status status : CourseTask.Status.values()) {
            statusFilter.addItem(status);
        }
        statusFilter.setToolTipText("按截止或完成状态筛选");
        fields.add(statusFilter);
        JButton search = new JButton("查找");
        search.addActionListener(event -> refreshResults(null));
        fields.add(search);
        JButton clear = new JButton("重置");
        clear.addActionListener(event -> resetFilters());
        fields.add(clear);
        filters.add(fields, BorderLayout.CENTER);

        JButton add = new JButton("新建作业");
        add.setBackground(TEAL);
        add.setForeground(Color.WHITE);
        add.setFont(add.getFont().deriveFont(Font.BOLD));
        add.addActionListener(event -> showEditor(null));
        filters.add(add, BorderLayout.EAST);
        return filters;
    }

    private void configureTable() {
        table.setRowHeight(38);
        table.setShowVerticalLines(false);
        table.setGridColor(PAPER);
        table.setSelectionBackground(new Color(218, 238, 237));
        table.setSelectionForeground(INK);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setPreferredSize(new Dimension(0, 35));
        table.getTableHeader().setFont(table.getFont().deriveFont(Font.BOLD));
        table.getColumnModel().getColumn(1).setPreferredWidth(265);
        table.getColumnModel().getColumn(3).setMinWidth(108);
        table.getColumnModel().getColumn(4).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable grid, Object value, boolean selected,
                                                            boolean focused, int row, int column) {
                super.getTableCellRendererComponent(grid, value, selected, focused, row, column);
                CourseTask.Status status = (CourseTask.Status) value;
                setForeground(switch (status) {
                    case OVERDUE -> new Color(161, 49, 39);
                    case SOON -> new Color(131, 83, 10);
                    case DONE -> TEAL;
                    case ACTIVE -> MUTED;
                });
                return this;
            }
        });
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout(12, 5));
        footer.setOpaque(false);
        result.setForeground(MUTED);
        footer.add(result, BorderLayout.NORTH);
        detail.setEditable(false);
        detail.setLineWrap(true);
        detail.setWrapStyleWord(true);
        detail.setBorder(BorderFactory.createEmptyBorder(8, 9, 6, 9));
        detail.setForeground(INK);
        JScrollPane detailScroll = new JScrollPane(detail);
        detailScroll.setBorder(BorderFactory.createLineBorder(new Color(212, 223, 229)));
        footer.add(detailScroll, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 7, 5));
        actions.setOpaque(false);
        actions.add(editButton);
        actions.add(doneButton);
        actions.add(deleteButton);
        footer.add(actions, BorderLayout.EAST);
        return footer;
    }

    private void installListeners() {
        keyword.addActionListener(event -> refreshResults(null));
        courseFilter.addActionListener(event -> refreshResults(null));
        statusFilter.addActionListener(event -> refreshResults(null));
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showDetails();
            }
        });
        editButton.addActionListener(event -> editSelected());
        doneButton.addActionListener(event -> toggleSelected());
        deleteButton.addActionListener(event -> deleteSelected());
    }

    private void refreshCourses() {
        Object previous = courseFilter.getSelectedItem();
        DefaultComboBoxModel<Object> items = new DefaultComboBoxModel<>();
        items.addElement(ALL_COURSES);
        for (String course : service.courses()) {
            items.addElement(course);
        }
        courseFilter.setModel(items);
        if (items.getIndexOf(previous) > 0) {
            courseFilter.setSelectedItem(previous);
        }
    }

    private void refreshResults(UUID selectId) {
        LocalDate today = service.today();
        String course = courseFilter.getSelectedIndex() > 0 ? (String) courseFilter.getSelectedItem() : null;
        Object statusValue = statusFilter.getSelectedItem();
        CourseTask.Status status = statusValue instanceof CourseTask.Status selected ? selected : null;
        List<CourseTask> all = service.search("", null, null, today);
        int overdue = 0;
        int soon = 0;
        int done = 0;
        for (CourseTask task : all) {
            switch (task.statusOn(today)) {
                case OVERDUE -> overdue++;
                case SOON -> soon++;
                case DONE -> done++;
                case ACTIVE -> { }
            }
        }
        todayLabel.setText("今天  " + today);
        counters.setText("临近截止 " + soon + "     已逾期 " + overdue + "     已完成 " + done);
        table.clearSelection();
        model.reset(service.search(keyword.getText(), course, status, today), today);
        result.setText("显示 " + model.rows.size() + " 条，共 " + all.size() + " 条作业");
        for (int row = 0; selectId != null && row < model.rows.size(); row++) {
            if (model.rows.get(row).id().equals(selectId)) {
                table.setRowSelectionInterval(row, row);
                table.scrollRectToVisible(table.getCellRect(row, 0, true));
                break;
            }
        }
        showDetails();
    }

    private void resetFilters() {
        keyword.setText("");
        courseFilter.setSelectedIndex(0);
        statusFilter.setSelectedIndex(0);
        refreshResults(null);
    }

    private CourseTask selectedTask() {
        int row = table.getSelectedRow();
        return row >= 0 && row < model.rows.size() ? model.rows.get(row) : null;
    }

    private UUID selectedId() {
        CourseTask task = selectedTask();
        return task == null ? null : task.id();
    }

    private void showDetails() {
        CourseTask task = selectedTask();
        editButton.setEnabled(task != null);
        doneButton.setEnabled(task != null);
        deleteButton.setEnabled(task != null);
        doneButton.setText(task != null && task.done() ? "撤销完成" : "标记完成");
        detail.setText(task == null ? "选择一条作业，查看提交要求或交付清单。" : task.submissionNote());
        detail.setCaretPosition(0);
    }

    private CourseTask requireSelection() {
        CourseTask task = selectedTask();
        if (task == null) {
            showError("请先在清单中选择一条作业。");
        }
        return task;
    }

    private void editSelected() {
        CourseTask task = requireSelection();
        if (task != null) {
            showEditor(task);
        }
    }

    private void showEditor(CourseTask existing) {
        JComboBox<CourseTask.Kind> type = new JComboBox<>(CourseTask.Kind.values());
        JTextField course = new JTextField(22);
        JTextField title = new JTextField(22);
        JTextField date = new JTextField(service.today().toString(), 22);
        JTextField note = new JTextField(22);
        JLabel noteLabel = new JLabel();
        type.addActionListener(event -> noteLabel.setText(((CourseTask.Kind) type.getSelectedItem()).detailLabel));
        if (existing != null) {
            type.setSelectedItem(existing.kind());
            course.setText(existing.course());
            title.setText(existing.title());
            date.setText(existing.dueDate().toString());
            note.setText(existing.details());
        }
        noteLabel.setText(((CourseTask.Kind) type.getSelectedItem()).detailLabel);
        JPanel labels = new JPanel(new GridLayout(0, 1, 0, 8));
        JPanel fields = new JPanel(new GridLayout(0, 1, 0, 8));
        for (JLabel label : new JLabel[]{new JLabel("作业类型"), new JLabel("课程"), new JLabel("作业名称"),
                new JLabel("截止日期（YYYY-MM-DD）"), noteLabel}) {
            labels.add(label);
        }
        for (Component field : new Component[]{type, course, title, date, note}) {
            fields.add(field);
        }
        JPanel form = new JPanel(new BorderLayout(14, 0));
        form.add(labels, BorderLayout.WEST);
        form.add(fields, BorderLayout.CENTER);

        String caption = existing == null ? "新建作业" : "编辑作业";
        while (JOptionPane.showOptionDialog(this, form, caption, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE, null, new String[]{"保存", "取消"}, "保存") == 0) {
            try {
                LocalDate due = LocalDate.parse(date.getText().strip());
                CourseTask.Kind kind = (CourseTask.Kind) type.getSelectedItem();
                CourseTask saved;
                if (existing == null) {
                    saved = service.add(kind, course.getText(), title.getText(), due, note.getText());
                } else {
                    saved = service.edit(existing.id(), kind, course.getText(), title.getText(), due, note.getText());
                }
                refreshCourses();
                resetFilters();
                refreshResults(saved.id());
                return;
            } catch (DateTimeParseException invalidDate) {
                showError("请输入有效日期，格式为 YYYY-MM-DD，例如 2026-12-08。");
            } catch (IllegalArgumentException invalidInput) {
                showError(invalidInput.getMessage());
            } catch (IOException failure) {
                showError("保存失败，原有作业仍保留。请检查数据目录是否可写后重试。");
            }
        }
    }

    private void toggleSelected() {
        CourseTask task = requireSelection();
        if (task != null) {
            try {
                service.toggleDone(task.id());
                refreshResults(task.id());
            } catch (IOException failure) {
                showError("保存失败，完成状态仍保留原值。");
            }
        }
    }

    private void deleteSelected() {
        CourseTask task = requireSelection();
        if (task == null || JOptionPane.showOptionDialog(this, "确定删除「" + task.title() + "」？", "删除作业",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE, null,
                new String[]{"删除", "取消"}, "取消") != 0) {
            return;
        }
        try {
            service.delete(task.id());
            refreshCourses();
            refreshResults(null);
        } catch (IOException failure) {
            showError("删除失败，作业仍保留。");
        }
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "操作提示", JOptionPane.WARNING_MESSAGE);
    }

    private static final class TaskTableModel extends AbstractTableModel {
        private final String[] columns = {"课程", "作业名称", "类型", "截止日期", "状态"};
        private List<CourseTask> rows = List.of();
        private LocalDate today = LocalDate.now();

        void reset(List<CourseTask> tasks, LocalDate date) {
            rows = tasks;
            today = date;
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return columns.length; }
        @Override public String getColumnName(int column) { return columns[column]; }

        @Override
        public Object getValueAt(int row, int column) {
            CourseTask task = rows.get(row);
            return switch (column) {
                case 0 -> task.course();
                case 1 -> task.title();
                case 2 -> task.kind();
                case 3 -> task.dueDate();
                case 4 -> task.statusOn(today);
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}

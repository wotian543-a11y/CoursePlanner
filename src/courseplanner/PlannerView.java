package courseplanner;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

final class PlannerView {
    static final String STYLESHEET = PlannerView.class.getResource("planner.css").toExternalForm();

    private static final Object ALL_COURSES = new Object() {
        @Override public String toString() { return "全部课程"; }
    };
    private static final String ALL_STATES = "全部状态";

    private final Stage stage;
    private final TaskService service;
    private final TextField keyword = new TextField();
    private final ComboBox<Object> courseFilter = new ComboBox<>();
    private final ComboBox<Object> statusFilter = new ComboBox<>();
    private final TableView<CourseTask> table = new TableView<>();
    private final Label dateLabel = new Label();
    private final Label soonCount = new Label();
    private final Label overdueCount = new Label();
    private final Label doneCount = new Label();
    private final Label result = new Label();
    private final TextArea detail = new TextArea();
    private final Button editButton = new Button("编辑");
    private final Button doneButton = new Button("标记完成");
    private final Button deleteButton = new Button("删除");
    private final Timeline dayWatcher;
    private LocalDate visibleDate;
    private boolean updatingFilters;

    PlannerView(Stage stage, TaskService service, boolean demo) {
        this.stage = stage;
        this.service = service;
        stage.setTitle("课程作业与截止日期管理系统" + (demo ? "（演示）" : ""));
        stage.setMinWidth(890);
        stage.setMinHeight(565);

        BorderPane root = new BorderPane(buildContent(demo));
        root.setTop(buildMenu());
        Scene scene = new Scene(root, 1040, 650);
        scene.getStylesheets().add(STYLESHEET);
        stage.setScene(scene);

        keyword.setOnAction(event -> refreshResults(null));
        courseFilter.setOnAction(this::filterChanged);
        statusFilter.setOnAction(this::filterChanged);
        table.getSelectionModel().selectedItemProperty().addListener((observable, before, after) -> showDetails());
        editButton.setOnAction(event -> editSelected());
        doneButton.setOnAction(event -> toggleSelected());
        deleteButton.setOnAction(event -> deleteSelected());
        refreshCourses();
        refreshResults(null);

        dayWatcher = new Timeline(new KeyFrame(Duration.seconds(30), event -> {
            if (!service.today().equals(visibleDate)) {
                CourseTask selected = table.getSelectionModel().getSelectedItem();
                refreshResults(selected == null ? null : selected.id());
            }
        }));
        dayWatcher.setCycleCount(Animation.INDEFINITE);
        dayWatcher.play();
    }

    void stop() {
        dayWatcher.stop();
    }

    private MenuBar buildMenu() {
        Menu tasks = new Menu("作业管理", null,
                menuItem("新建作业", () -> showEditor(null)),
                menuItem("编辑所选作业", this::editSelected),
                menuItem("切换完成状态", this::toggleSelected),
                menuItem("删除所选作业", this::deleteSelected),
                new SeparatorMenuItem(),
                menuItem("退出", stage::close));
        Menu view = new Menu("视图", null,
                menuItem("查找作业", keyword::requestFocus),
                menuItem("重置筛选", () -> resetFilters(null)));
        return new MenuBar(tasks, view);
    }

    private MenuItem menuItem(String text, Runnable action) {
        MenuItem item = new MenuItem(text);
        item.setOnAction(event -> action.run());
        return item;
    }

    private VBox buildContent(boolean demo) {
        configureTable();
        Label title = new Label("课程作业与截止日期管理");
        title.getStyleClass().add("page-title");
        dateLabel.getStyleClass().add("date-label");
        HBox heading = new HBox(12, title, spacer(), dateLabel);
        heading.setAlignment(Pos.CENTER_LEFT);
        if (demo) {
            Label demoLabel = new Label("演示清单");
            demoLabel.getStyleClass().add("demo-label");
            heading.getChildren().add(demoLabel);
        }

        HBox metrics = new HBox(12,
                metric("临近截止", soonCount, "soon"),
                metric("已逾期", overdueCount, "overdue"),
                metric("已完成", doneCount, "done"));
        VBox content = new VBox(14, heading, metrics, buildFilters(), table, buildDetails());
        content.getStyleClass().add("workspace");
        VBox.setVgrow(table, Priority.ALWAYS);
        return content;
    }

    private VBox metric(String caption, Label count, String tone) {
        Label label = new Label(caption);
        label.getStyleClass().add("metric-label");
        count.getStyleClass().add("metric-value");
        VBox metric = new VBox(3, label, count);
        metric.getStyleClass().addAll("metric-card", tone);
        metric.setPrefWidth(0);
        metric.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(metric, Priority.ALWAYS);
        return metric;
    }

    private HBox buildFilters() {
        keyword.setPromptText("搜索课程名或作业名称");
        keyword.setAccessibleText("关键词");
        keyword.setPrefWidth(215);
        courseFilter.setAccessibleText("按课程筛选");
        courseFilter.setPrefWidth(145);
        statusFilter.setAccessibleText("按状态筛选");
        statusFilter.setPrefWidth(125);
        statusFilter.getItems().add(ALL_STATES);
        statusFilter.getItems().addAll(List.of(CourseTask.Status.values()));
        statusFilter.getSelectionModel().selectFirst();

        Button search = new Button("查找");
        search.setOnAction(event -> refreshResults(null));
        Button reset = new Button("重置");
        reset.setOnAction(event -> resetFilters(null));
        Button add = new Button("新建作业");
        add.getStyleClass().add("primary-button");
        add.setOnAction(event -> showEditor(null));
        HBox filters = new HBox(8, keyword, courseFilter, statusFilter, search, reset, spacer(), add);
        filters.setAlignment(Pos.CENTER_LEFT);
        return filters;
    }

    private void configureTable() {
        table.setFixedCellSize(42);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        Label empty = new Label("没有符合条件的作业");
        empty.getStyleClass().add("muted-label");
        table.setPlaceholder(empty);
        TableColumn<CourseTask, CourseTask.Status> status = column("状态", 145,
                task -> task.statusOn(visibleDate));
        status.setCellFactory(column -> new TableCell<>() {
            private final Label badge = new Label();

            @Override
            protected void updateItem(CourseTask.Status value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    setGraphic(null);
                } else {
                    badge.setText(value.toString());
                    badge.getStyleClass().setAll("label", "status-pill", switch (value) {
                        case SOON -> "soon";
                        case OVERDUE -> "overdue";
                        case DONE -> "done";
                        case ACTIVE -> "active";
                    });
                    setGraphic(badge);
                }
            }
        });
        table.getColumns().setAll(List.of(
                column("课程", 178, CourseTask::course),
                column("作业名称", 325, CourseTask::title),
                column("类型", 150, CourseTask::kind),
                column("截止日期", 150, CourseTask::dueDate),
                status));
    }

    private <T> TableColumn<CourseTask, T> column(String title, double width, Function<CourseTask, T> value) {
        TableColumn<CourseTask, T> column = new TableColumn<>(title);
        column.setMinWidth(100);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setReorderable(false);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        return column;
    }

    private VBox buildDetails() {
        result.getStyleClass().add("muted-label");
        Label title = new Label("作业详情");
        title.getStyleClass().add("section-title");
        detail.setEditable(false);
        detail.setWrapText(true);
        detail.setPrefRowCount(2);
        detail.setAccessibleText("提交要求或交付清单");
        detail.getStyleClass().add("task-detail");
        VBox description = new VBox(4, title, detail);
        HBox.setHgrow(description, Priority.ALWAYS);
        deleteButton.getStyleClass().add("danger-button");
        HBox actions = new HBox(8, editButton, doneButton, deleteButton);
        actions.setAlignment(Pos.CENTER_RIGHT);
        HBox detailPanel = new HBox(16, description, actions);
        detailPanel.setAlignment(Pos.CENTER_LEFT);
        detailPanel.getStyleClass().add("detail-panel");
        return new VBox(8, result, detailPanel);
    }

    private Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    private void filterChanged(ActionEvent event) {
        if (!updatingFilters) {
            refreshResults(null);
        }
    }

    private void refreshCourses() {
        Object previous = courseFilter.getValue();
        updateFilters(() -> {
            courseFilter.getItems().setAll(ALL_COURSES);
            courseFilter.getItems().addAll(service.courses());
            courseFilter.setValue(courseFilter.getItems().contains(previous) ? previous : ALL_COURSES);
        });
    }

    private void resetFilters(UUID selectId) {
        updateFilters(() -> {
            keyword.clear();
            courseFilter.getSelectionModel().selectFirst();
            statusFilter.getSelectionModel().selectFirst();
        });
        refreshResults(selectId);
    }

    private void updateFilters(Runnable change) {
        updatingFilters = true;
        try {
            change.run();
        } finally {
            updatingFilters = false;
        }
    }

    private void refreshResults(UUID selectId) {
        LocalDate today = service.today();
        visibleDate = today;
        String course = courseFilter.getValue() instanceof String selected ? selected : null;
        CourseTask.Status status = statusFilter.getValue() instanceof CourseTask.Status selected ? selected : null;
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
        dateLabel.setText("今天  " + today);
        soonCount.setText(Integer.toString(soon));
        overdueCount.setText(Integer.toString(overdue));
        doneCount.setText(Integer.toString(done));

        List<CourseTask> matches = service.search(keyword.getText(), course, status, today);
        table.getSelectionModel().clearSelection();
        table.getItems().setAll(matches);
        table.refresh();
        result.setText("显示 " + matches.size() + " 条，共 " + all.size() + " 条作业");
        for (int index = 0; selectId != null && index < matches.size(); index++) {
            if (matches.get(index).id().equals(selectId)) {
                table.getSelectionModel().select(index);
                table.scrollTo(index);
                break;
            }
        }
        showDetails();
    }

    private void showDetails() {
        CourseTask task = table.getSelectionModel().getSelectedItem();
        editButton.setDisable(task == null);
        doneButton.setDisable(task == null);
        deleteButton.setDisable(task == null);
        doneButton.setText(task != null && task.done() ? "撤销完成" : "标记完成");
        detail.setText(task == null ? "选择一条作业，查看提交要求或交付清单。" : task.submissionNote());
        detail.positionCaret(0);
    }

    private CourseTask requireSelection() {
        CourseTask task = table.getSelectionModel().getSelectedItem();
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
        ComboBox<CourseTask.Kind> kind = new ComboBox<>(FXCollections.observableArrayList(CourseTask.Kind.values()));
        kind.setValue(existing == null ? CourseTask.Kind.WRITTEN : existing.kind());
        kind.setMaxWidth(Double.MAX_VALUE);
        TextField course = new TextField(existing == null ? "" : existing.course());
        TextField title = new TextField(existing == null ? "" : existing.title());
        TextField date = new TextField((existing == null ? service.today() : existing.dueDate()).toString());
        TextField note = new TextField(existing == null ? "" : existing.details());
        note.setPromptText("选填");
        Label noteLabel = new Label(kind.getValue().detailLabel);
        noteLabel.setLabelFor(note);
        kind.valueProperty().addListener((observable, before, after) -> noteLabel.setText(after.detailLabel));

        GridPane form = new GridPane();
        form.getStyleClass().add("editor-form");
        form.addRow(0, fieldLabel("作业类型", kind), kind);
        form.addRow(1, fieldLabel("课程", course), course);
        form.addRow(2, fieldLabel("作业名称", title), title);
        form.addRow(3, fieldLabel("截止日期（YYYY-MM-DD）", date), date);
        form.addRow(4, noteLabel, note);
        GridPane.setHgrow(course, Priority.ALWAYS);
        Label error = new Label();
        error.getStyleClass().add("form-error");
        error.setWrapText(true);
        error.visibleProperty().bind(error.textProperty().isNotEmpty());
        error.managedProperty().bind(error.visibleProperty());
        form.add(error, 0, 5, 2, 1);

        Dialog<ButtonType> dialog = new Dialog<>();
        styleDialog(dialog, existing == null ? "新建作业" : "编辑作业");
        dialog.getDialogPane().setContent(form);
        ButtonType save = new ButtonType("保存", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().setAll(save, cancel);
        Button saveButton = (Button) dialog.getDialogPane().lookupButton(save);
        saveButton.getStyleClass().add("primary-button");
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            try {
                LocalDate due = LocalDate.parse(date.getText().strip());
                CourseTask saved = existing == null
                        ? service.add(kind.getValue(), course.getText(), title.getText(), due, note.getText())
                        : service.edit(existing.id(), kind.getValue(), course.getText(), title.getText(), due, note.getText());
                refreshCourses();
                resetFilters(saved.id());
            } catch (DateTimeParseException invalidDate) {
                event.consume();
                error.setText("请输入有效日期，格式为 YYYY-MM-DD，例如 2026-12-08。");
                date.requestFocus();
            } catch (IllegalArgumentException invalidInput) {
                event.consume();
                error.setText(invalidInput.getMessage());
            } catch (IOException failure) {
                event.consume();
                error.setText("保存失败，原有作业仍保留。请检查数据目录是否可写后重试。");
            }
        });
        dialog.setOnShown(event -> course.requestFocus());
        dialog.showAndWait();
    }

    private Label fieldLabel(String text, Region field) {
        Label label = new Label(text);
        label.setLabelFor(field);
        return label;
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
        if (task == null) {
            return;
        }
        ButtonType delete = new ButtonType("删除", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "确定删除「" + task.title() + "」？", delete, cancel);
        styleDialog(confirm, "删除作业");
        Button confirmation = (Button) confirm.getDialogPane().lookupButton(delete);
        confirmation.setDefaultButton(false);
        confirmation.getStyleClass().add("danger-button");
        ((Button) confirm.getDialogPane().lookupButton(cancel)).setDefaultButton(true);
        if (confirm.showAndWait().orElse(cancel) == delete) {
            try {
                service.delete(task.id());
                refreshCourses();
                refreshResults(null);
            } catch (IOException failure) {
                showError("删除失败，作业仍保留。");
            }
        }
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING, message, new ButtonType("确定", ButtonBar.ButtonData.OK_DONE));
        styleDialog(alert, "操作提示");
        alert.showAndWait();
    }

    private void styleDialog(Dialog<?> dialog, String title) {
        dialog.initOwner(stage);
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.getDialogPane().getStylesheets().add(STYLESHEET);
    }
}

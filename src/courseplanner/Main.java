package courseplanner;

import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;

public final class Main {
    private Main() { }

    public static void main(String[] args) throws Exception {
        boolean demo = args.length == 1 && args[0].equals("--demo");
        if (args.length > 0 && !demo) {
            System.err.println("Usage: java -jar CoursePlanner.jar [--demo]");
            return;
        }
        Path file = Path.of("data", demo ? "demo-tasks.tsv" : "tasks.tsv").toAbsolutePath();
        Path lockFile = file.resolveSibling(file.getFileName() + ".lock");
        try {
            Files.createDirectories(file.getParent());
            try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock lock = channel.tryLock()) {
                if (lock == null) {
                    showStartupError("这份作业清单已在另一个窗口中打开。");
                    return;
                }
                openPlanner(file, demo);
            }
        } catch (IOException failure) {
            System.err.println(failure.getMessage());
            showStartupError("无法打开作业数据。\n" + failure.getMessage());
        }
    }

    private static void openPlanner(Path file, boolean demo) throws Exception {
        TsvTaskStore store = new TsvTaskStore(file);
        Clock clock = Clock.systemDefaultZone();
        if (demo && Files.notExists(file)) {
            store.save(demoTasks(LocalDate.now(clock)));
        }
        TaskService service = new TaskService(store, clock);
        CountDownLatch closeSignal = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            setupLook();
            PlannerFrame planner = new PlannerFrame(service, demo);
            planner.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent event) {
                    closeSignal.countDown();
                }
            });
            planner.setVisible(true);
        });
        closeSignal.await();
    }

    static List<CourseTask> demoTasks(LocalDate today) {
        return List.of(
                CourseTask.create(CourseTask.Kind.WRITTEN, UUID.randomUUID(), "数据结构", "栈与队列练习",
                        today.minusDays(1), "完成教材第 3 章练习，提交 PDF。", false),
                CourseTask.create(CourseTask.Kind.WRITTEN, UUID.randomUUID(), "大学英语", "阅读笔记",
                        today, "提交两篇阅读笔记和词汇表。", true),
                CourseTask.create(CourseTask.Kind.WRITTEN, UUID.randomUUID(), "数据库原理", "SQL 查询练习",
                        today.plusDays(2), "提交 5 条查询语句及运行结果。", false),
                CourseTask.create(CourseTask.Kind.PROJECT, UUID.randomUUID(), "Java 程序设计", "Swing 小组作品",
                        today.plusDays(3), "源代码、使用说明及运行截图。", false),
                CourseTask.create(CourseTask.Kind.PROJECT, UUID.randomUUID(), "数据结构", "图搜索可视化",
                        today.plusDays(8), "项目源代码、样例图和运行说明。", false));
    }

    static void setupLook() {
        FontUIResource font = new FontUIResource(new Font("Microsoft YaHei UI", Font.PLAIN, 14));
        UIManager.getLookAndFeelDefaults().remove("MenuBar.gradient");
        UIManager.getLookAndFeelDefaults().remove("Button.gradient");
        for (Object key : UIManager.getDefaults().keySet().toArray()) {
            if (UIManager.get(key) instanceof Font) {
                UIManager.put(key, font);
            }
        }
        UIManager.put("OptionPane.buttonFont", font);
    }

    private static void showStartupError(String message) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            setupLook();
            JOptionPane.showMessageDialog(null, message, "课程作业管理", JOptionPane.ERROR_MESSAGE);
        });
    }
}

package courseplanner;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

final class TsvTaskStore implements TaskStore {
    private static final String HEADER = "COURSE_PLANNER\t1";
    private final Path path;

    TsvTaskStore(Path path) {
        this.path = path.toAbsolutePath().normalize();
    }

    @Override
    public List<CourseTask> load() throws IOException {
        BufferedReader reader;
        try {
            reader = Files.newBufferedReader(path, StandardCharsets.UTF_8);
        } catch (NoSuchFileException missing) {
            return new ArrayList<>();
        }

        try (reader) {
            if (!HEADER.equals(reader.readLine())) {
                throw new IOException("数据文件的版本标记无效。");
            }
            List<CourseTask> tasks = new ArrayList<>();
            Set<UUID> identifiers = new HashSet<>();
            int lineNumber = 1;
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                try {
                    CourseTask task = parse(line);
                    if (!identifiers.add(task.id())) {
                        throw new IllegalArgumentException("存在重复编号。");
                    }
                    tasks.add(task);
                } catch (IllegalArgumentException | DateTimeParseException invalid) {
                    throw new IOException("数据文件第 " + lineNumber + " 行格式无效。", invalid);
                }
            }
            return tasks;
        }
    }

    private CourseTask parse(String line) {
        // -1 保留末尾的空备注列。
        String[] fields = line.split("\t", -1);
        if (fields.length != 7 || !(fields[5].equals("0") || fields[5].equals("1"))) {
            throw new IllegalArgumentException("字段数量或完成标记无效。");
        }
        return CourseTask.create(CourseTask.Kind.valueOf(fields[1]), UUID.fromString(fields[0]),
                fields[2], fields[3], LocalDate.parse(fields[4]), fields[6], fields[5].equals("1"));
    }

    @Override
    public void save(List<CourseTask> tasks) throws IOException {
        Path temporary = Files.createTempFile(path.getParent(), "course-planner-", ".tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                writer.write(HEADER);
                writer.newLine();
                for (CourseTask task : tasks) {
                    writer.write(String.join("\t", task.id().toString(), task.kind().name(), task.course(),
                            task.title(), task.dueDate().toString(), task.done() ? "1" : "0", task.details()));
                    writer.newLine();
                }
            }
            // 仅在临时文件写完并关闭后替换原文件。
            try {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException failure) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }
}

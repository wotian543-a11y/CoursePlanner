package courseplanner;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** 一条作业记录。修改记录时创建新对象，方便在保存失败时保留原状态。 */
abstract class CourseTask {
    enum Kind {
        WRITTEN("书面作业", "提交要求"),
        PROJECT("项目作业", "交付清单");

        final String label;
        final String detailLabel;

        Kind(String label, String detailLabel) {
            this.label = label;
            this.detailLabel = detailLabel;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    enum Status {
        ACTIVE("待完成"), SOON("临近截止"), OVERDUE("已逾期"), DONE("已完成");

        final String label;

        Status(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final UUID id;
    private final String course;
    private final String title;
    private final LocalDate dueDate;
    private final String details;
    private final boolean done;

    private CourseTask(UUID id, String course, String title, LocalDate dueDate,
                       String details, boolean done) {
        this.id = Objects.requireNonNull(id);
        this.course = cleanText(course, "课程", 30, true);
        this.title = cleanText(title, "作业名称", 50, true);
        this.dueDate = Objects.requireNonNull(dueDate);
        this.details = cleanText(details, "备注", 120, false);
        this.done = done;
    }

    static CourseTask create(Kind kind, UUID id, String course, String title,
                             LocalDate dueDate, String details, boolean done) {
        return switch (kind) {
            case WRITTEN -> new Written(id, course, title, dueDate, details, done);
            case PROJECT -> new Project(id, course, title, dueDate, details, done);
        };
    }

    abstract Kind kind();

    abstract String submissionNote();

    UUID id() { return id; }
    String course() { return course; }
    String title() { return title; }
    LocalDate dueDate() { return dueDate; }
    String details() { return details; }
    boolean done() { return done; }

    Status statusOn(LocalDate today) {
        if (done) {
            return Status.DONE;
        }
        if (dueDate.isBefore(today)) {
            return Status.OVERDUE;
        }
        if (!dueDate.isAfter(today.plusDays(3))) {
            return Status.SOON;
        }
        return Status.ACTIVE;
    }

    CourseTask withDone(boolean newValue) {
        return create(kind(), id, course, title, dueDate, details, newValue);
    }

    private static String cleanText(String raw, String field, int maxLength, boolean required) {
        String value = Objects.requireNonNull(raw).strip();
        if (required && value.isEmpty()) {
            throw new IllegalArgumentException(field + "不能为空。");
        }
        if (value.length() > maxLength || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(field + "须在 " + maxLength + " 字以内，且只能填写一行。");
        }
        return value;
    }

    private static final class Written extends CourseTask {
        Written(UUID id, String course, String title, LocalDate dueDate, String details, boolean done) {
            super(id, course, title, dueDate, details, done);
        }

        @Override Kind kind() { return Kind.WRITTEN; }

        @Override String submissionNote() {
            return "提交要求：" + (details().isEmpty() ? "暂无" : details());
        }
    }

    private static final class Project extends CourseTask {
        Project(UUID id, String course, String title, LocalDate dueDate, String details, boolean done) {
            super(id, course, title, dueDate, details, done);
        }

        @Override Kind kind() { return Kind.PROJECT; }

        @Override String submissionNote() {
            return "交付清单：" + (details().isEmpty() ? "暂无" : details());
        }
    }
}

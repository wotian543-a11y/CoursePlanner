package courseplanner;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class TaskService {
    private final TaskStore store;
    private final Clock clock;
    private List<CourseTask> tasks;

    TaskService(TaskStore store, Clock clock) throws IOException {
        this.store = store;
        this.clock = clock;
        this.tasks = new ArrayList<>(store.load());
    }

    LocalDate today() {
        return LocalDate.now(clock);
    }

    List<String> courses() {
        return tasks.stream().map(CourseTask::course).distinct().sorted().toList();
    }

    List<CourseTask> search(String keyword, String course, CourseTask.Status status, LocalDate today) {
        String query = keyword.strip().toLowerCase(Locale.ROOT);
        List<CourseTask> matches = new ArrayList<>();
        for (CourseTask task : tasks) {
            String searchable = (task.title() + " " + task.course()).toLowerCase(Locale.ROOT);
            if (searchable.contains(query) && (course == null || course.equals(task.course()))
                    && (status == null || status == task.statusOn(today))) {
                matches.add(task);
            }
        }
        // 未完成且尚未过期的作业排在最前，其次是逾期作业，最后是已完成作业。
        Comparator<CourseTask> byGroup = Comparator.comparingInt(task -> switch (task.statusOn(today)) {
            case ACTIVE, SOON -> 0;
            case OVERDUE -> 1;
            case DONE -> 2;
        });
        Comparator<CourseTask> byDate = Comparator.comparing(CourseTask::dueDate);
        // 同组内只有逾期作业按日期倒序，便于先看到刚过期的作业。
        matches.sort(byGroup.thenComparing((left, right) -> left.statusOn(today) == CourseTask.Status.OVERDUE
                        ? byDate.compare(right, left) : byDate.compare(left, right))
                .thenComparing(CourseTask::title));
        return matches;
    }

    CourseTask add(CourseTask.Kind kind, String course, String title, LocalDate date, String note)
            throws IOException {
        CourseTask task = CourseTask.create(kind, UUID.randomUUID(), course, title, date, note, false);
        List<CourseTask> next = new ArrayList<>(tasks);
        next.add(task);
        saveChanges(next);
        return task;
    }

    CourseTask edit(UUID id, CourseTask.Kind kind, String course, String title, LocalDate date, String note)
            throws IOException {
        int index = indexOf(id);
        CourseTask task = CourseTask.create(kind, id, course, title, date, note, tasks.get(index).done());
        replace(index, task);
        return task;
    }

    CourseTask toggleDone(UUID id) throws IOException {
        int index = indexOf(id);
        CourseTask task = tasks.get(index);
        CourseTask updated = task.withDone(!task.done());
        replace(index, updated);
        return updated;
    }

    void delete(UUID id) throws IOException {
        List<CourseTask> next = new ArrayList<>(tasks);
        next.remove(indexOf(id));
        saveChanges(next);
    }

    private int indexOf(UUID id) {
        for (int index = 0; index < tasks.size(); index++) {
            if (tasks.get(index).id().equals(id)) {
                return index;
            }
        }
        throw new IllegalArgumentException("找不到这条作业。");
    }

    private void replace(int index, CourseTask task) throws IOException {
        List<CourseTask> next = new ArrayList<>(tasks);
        next.set(index, task);
        saveChanges(next);
    }

    private void saveChanges(List<CourseTask> next) throws IOException {
        store.save(next);
        tasks = next;
    }
}

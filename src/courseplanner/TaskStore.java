package courseplanner;

import java.io.IOException;
import java.util.List;

interface TaskStore {
    List<CourseTask> load() throws IOException;

    void save(List<CourseTask> tasks) throws IOException;
}

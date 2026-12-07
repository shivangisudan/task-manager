package event;

/** Observer: gets notified when something happens to a task. */
public interface TaskEventListener {
    void onEvent(TaskEvent event);
}

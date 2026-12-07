package event;

/** Prints every event to the console. */
public final class ConsoleLogListener implements TaskEventListener {
    @Override
    public void onEvent(TaskEvent event) {
        System.out.println("EVENT " + event);
    }
}

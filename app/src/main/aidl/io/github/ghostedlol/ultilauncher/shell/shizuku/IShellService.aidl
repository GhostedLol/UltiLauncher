package io.github.ghostedlol.ultilauncher.shell.shizuku;

/** Runs in Shizuku's shell-uid process; see ShellService. */
interface IShellService {
    /** Shizuku calls this transaction code to stop a user service. */
    void destroy() = 16777114;

    /** Recent tasks of the current user, newest first, each encoded by ShellTask.encode. */
    List<String> recentTasks(int max) = 1;

    /** Brings task [taskId] to the front. False when Android refused. */
    boolean moveTaskToFront(int taskId) = 2;

    /** Ends task [taskId], like swiping it away in recents. */
    boolean removeTask(int taskId) = 3;

    /** Package of the focused task, or null. */
    String frontPackage() = 4;

    /** Low-resolution snapshot of task [taskId] as JPEG bytes, or null. */
    byte[] taskThumbnail(int taskId) = 5;

    /** Starts [component] ("pkg/Class") in a freeform window, then sizes it to the given pixel bounds. */
    boolean startFreeform(String component, int left, int top, int right, int bottom) = 6;

    /** Sets how wide the right edge back gesture is ("0" off, "null" default). Returns the old value, or null on failure. */
    String swapRightBackScale(String value) = 7;
}

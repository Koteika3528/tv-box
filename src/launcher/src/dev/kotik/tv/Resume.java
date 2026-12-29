package dev.kotik.tv;

import android.app.ActivityManager;
import android.app.ActivityOptions;
import java.lang.reflect.Method;
import java.util.List;

/** Run by update.sh as root after its restart: Resume TASK PACKAGE. Brings the program that was on the screen back from the list of recent ones,
 *  with its own page; prints OK, or FAIL when it is not in the list. */
public final class Resume {
    public static void main(String[] a) {
        try {
            int task = Integer.parseInt(a[0]);
            Object m = android.app.ActivityTaskManager.getService();
            Object l = call(m, "getRecentTasks", 50, 0, 0);
            int found = -1;
            for (Object o : (List<?>) call(l, "getList")) {
                ActivityManager.RecentTaskInfo t = (ActivityManager.RecentTaskInfo) o;
                String p = t.baseIntent.getComponent() == null ? "" : t.baseIntent.getComponent().getPackageName();
                if (!p.equals(a[1])) continue;
                if (found < 0 || t.taskId == task) found = t.taskId;
            }
            if (found < 0) throw new IllegalStateException("not in the list");
            System.out.println("OK " + found + " " + call(m, "startActivityFromRecents", found, ActivityOptions.makeBasic().toBundle()));
        } catch (Throwable t) { System.out.println("FAIL " + t + " " + t.getCause()); }
        System.exit(0);
    }

    private static Object call(Object o, String n, Object... a) throws Exception {
        for (Method m : o.getClass().getMethods())
            if (m.getName().equals(n) && m.getParameterCount() == a.length) { m.setAccessible(true); return m.invoke(o, a); }
        throw new NoSuchMethodException(n);
    }
}

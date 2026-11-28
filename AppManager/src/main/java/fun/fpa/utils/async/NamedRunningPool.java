package fun.fpa.utils.async;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Named worker pools with bounded concurrency and idle worker retirement. */
public class NamedRunningPool {
    private static final ConcurrentHashMap<String, ThreadPoolExecutor> POOLS = new ConcurrentHashMap<>();

    public static void submit(String name, int maxThread, Runnable run) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(run, "run");
        if (maxThread <= 0) throw new IllegalArgumentException("maxThread must be positive");
        String tag = name + "_" + maxThread;
        POOLS.computeIfAbsent(tag, key -> {
            ThreadPoolExecutor pool = new ThreadPoolExecutor(maxThread, maxThread,
                    1, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> new Thread(task, key));
            pool.allowCoreThreadTimeOut(true);
            return pool;
        }).execute(run);
    }
}

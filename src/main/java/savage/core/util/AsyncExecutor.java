package savage.core.util;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

public class AsyncExecutor {
    private final ExecutorService executorService;

    public AsyncExecutor() {
        this.executorService = Executors.newFixedThreadPool(4, new SavsThreadFactory());
    }

    public void submit(Runnable runnable) {
        executorService.submit(runnable);
    }

    public void shutdown() {
        executorService.shutdown();
    }

    public ExecutorService getService() {
        return executorService;
    }

    private static class SavsThreadFactory implements ThreadFactory {
        private final AtomicInteger threadId = new AtomicInteger(1);

        @Override
        public Thread newThread(Runnable r) {
            Thread thread = new Thread(r);
            thread.setName(String.format("SavsCore-Worker-%d", threadId.getAndIncrement()));
            thread.setDaemon(true);
            return thread;
        }
    }
}

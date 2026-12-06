package ru.morgan.oldgames.core.concurrent;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Фабрики фоновых исполнителей. Потоки создаются только явным
 * {@link ThreadPoolExecutor} с именованным {@link ThreadFactory} и
 * ограниченной очередью (P0: без фабричных методов {@code Executors}).
 */
public final class Threads {

    private Threads() {
    }

    public static ThreadPoolExecutor singleThread(String name) {
        ThreadFactory factory = new NamedThreadFactory(name);
        return new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(64), factory,
                new ThreadPoolExecutor.CallerRunsPolicy());
    }

    private static final class NamedThreadFactory implements ThreadFactory {

        private final String prefix;
        private final AtomicInteger counter = new AtomicInteger();

        private NamedThreadFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, prefix + "-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        }
    }
}

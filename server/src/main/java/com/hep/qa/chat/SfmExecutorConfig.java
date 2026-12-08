package com.hep.qa.chat;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 问答流后台线程池。
 *
 * <p>线程设为守护线程，且 Bean 销毁时 shutdown，避免测试 JVM 因非守护线程无法退出。</p>
 */
@Configuration
public class SfmExecutorConfig {

    @Bean(name = "sfmExecutor", destroyMethod = "shutdown")
    public ExecutorService sfmExecutor() {
        ThreadFactory threadFactory = new ThreadFactory() {

            private final AtomicInteger sequence = new AtomicInteger();

            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "sfm-chat-" + sequence.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            }
        };
        return new ThreadPoolExecutor(2, 8, 60L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<Runnable>(128), threadFactory);
    }
}

package com.hep.qa.chat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 问答流后台线程池。
 *
 * <p>核心线程数与最大线程数一致，避免请求先排队导致实际并发只有 corePoolSize；
 * 队列容量固定，过载时由 AbortPolicy 明确拒绝，由控制器清理 pending 记录并返回 503。
 * 线程设为守护线程，且 Bean 销毁时 shutdown，避免测试 JVM 因非守护线程无法退出。</p>
 */
@Configuration
public class SfmExecutorConfig {

    @Bean(name = "sfmExecutor", destroyMethod = "shutdown")
    public ExecutorService sfmExecutor(@Value("${app.chat.concurrency:8}") int concurrency) {
        int poolSize = concurrency > 0 ? concurrency : 8;
        ThreadFactory threadFactory = new ThreadFactory() {

            private final AtomicInteger sequence = new AtomicInteger();

            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "sfm-chat-" + sequence.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            }
        };
        return new ThreadPoolExecutor(poolSize, poolSize, 60L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<Runnable>(8), threadFactory,
                new ThreadPoolExecutor.AbortPolicy());
    }
}

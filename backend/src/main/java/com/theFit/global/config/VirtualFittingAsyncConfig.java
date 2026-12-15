package com.theFit.global.config;

import com.theFit.domain.virtualfitting.model.VirtualFittingQueueCapacity;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableScheduling
@ConditionalOnProperty(
        name = "app.virtual-fitting.scheduler.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class VirtualFittingAsyncConfig {

    @Bean(name = "virtualFittingExecutor")
    public ThreadPoolTaskExecutor virtualFittingExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(VirtualFittingQueueCapacity.WORKER_COUNT);
        executor.setMaxPoolSize(VirtualFittingQueueCapacity.WORKER_COUNT);
        executor.setQueueCapacity(VirtualFittingQueueCapacity.WAITING_QUEUE_CAPACITY);
        executor.setThreadNamePrefix("virtual-fitting-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }
}

package com.theFit.domain.virtualfitting.model;

public final class VirtualFittingQueueCapacity {
    public static final int WORKER_COUNT = 2;
    public static final int WAITING_QUEUE_CAPACITY = 8;
    public static final int MAX_ACTIVE_JOBS = WORKER_COUNT + WAITING_QUEUE_CAPACITY;

    private VirtualFittingQueueCapacity() {
    }
}

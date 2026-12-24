package ru.itpark.websocketchat.infrastructure.redis.distributedlocks

import java.time.Duration


interface DistributedLockService {

    fun <T> withLock(
        lockName: String,
        waitTime: Duration,
        leaseTime: Duration,
        action: () -> T
    ): T?

}
package ru.itpark.websocketchat.infrastructure.redis.distributedlocks

import org.redisson.api.RedissonClient
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Duration
import java.util.concurrent.TimeUnit

@Service
class RedissonDistributedLockService(
    private val redisson: RedissonClient,
) : DistributedLockService {

    private val logger = LoggerFactory.getLogger(DistributedLockService::class.java)

    override fun <T> withLock(
        lockName: String,
        waitTime: Duration,
        leaseTime: Duration,
        action: () -> T,
    ) : T? {

        val lock = redisson.getLock(lockName)

        val acquired = lock.tryLock(
            waitTime.toMillis(),
            leaseTime.toMillis(),
            TimeUnit.MILLISECONDS
        )

        if (!acquired) {
            logger.info("Lock was not acquired: {}", lockName)
            return null
        }

        return try {
            logger.info("Lock acquired: {}", lockName)
            action()
        } finally {

            if (lock.isHeldByCurrentThread) {
                lock.unlock()
                logger.info("Lock released: {}", lockName)
            }

        }

    }


}
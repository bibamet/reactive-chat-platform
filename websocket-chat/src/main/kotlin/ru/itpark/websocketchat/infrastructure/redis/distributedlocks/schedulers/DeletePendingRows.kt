package ru.itpark.websocketchat.infrastructure.redis.distributedlocks.schedulers

import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import ru.itpark.websocketchat.application.files.FilesService
import ru.itpark.websocketchat.infrastructure.redis.distributedlocks.DistributedLockService
import java.time.Duration

@Service
class DeletePendingRows(
    private val filesService: FilesService,
    private val lockService: DistributedLockService,
) {

    private val logger = LoggerFactory.getLogger(DeletePendingRows::class.java)

    @Scheduled(cron = "0 0 1 * * *")
    fun deletePendingRows() {

        logger.info("Before deleting pending rows")

        lockService.withLock(
            lockName = "lock:files:pending-upload-cleanup",
            waitTime = Duration.ZERO,
            leaseTime = Duration.ofSeconds(30)
        ) {
            cleanUpPendingUploads()
        }

        logger.info("After deleting pending rows")
    }

    private fun cleanUpPendingUploads() = runBlocking {
        filesService.cleanupPendingUploads()
    }

}
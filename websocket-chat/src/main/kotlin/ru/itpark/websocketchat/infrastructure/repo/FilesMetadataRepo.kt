
package ru.itpark.websocketchat.infrastructure.repo

import org.springframework.data.r2dbc.repository.Modifying
import org.springframework.data.r2dbc.repository.Query
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository
import ru.itpark.websocketchat.domain.files.FilesMetadata

@Repository
interface FilesMetadataRepo :
    CoroutineCrudRepository<FilesMetadata, Long> {

    suspend fun findByObjectKey(key: String): FilesMetadata?

    @Modifying
    @Query(
        """
        UPDATE files_metadata
        SET upload_status = 'UPLOADED'
        WHERE id = :fileId
          AND user_id = :userId
          AND upload_status = 'PENDING'
        """
    )
    suspend fun markUploaded(
        fileId: Long,
        userId: Long,
    ): Int

    @Query(
        """
        DELETE FROM files_metadata
        WHERE upload_status = 'PENDING'
          AND uploaded_at <= NOW() - INTERVAL '1 hour'
        """
    )
    suspend fun cleanupPendingUploads()
}

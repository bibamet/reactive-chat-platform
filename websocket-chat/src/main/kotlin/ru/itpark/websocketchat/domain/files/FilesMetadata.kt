package ru.itpark.websocketchat.domain.files

import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Column
import org.springframework.data.relational.core.mapping.Table
import ru.itpark.websocketchat.domain.files.enums.FileStatus

@Table("files_metadata")
data class FilesMetadata(
    @Id
    val id: Long?,
    @Column("message_id")
    val messageId: Long,
    @Column("chat_id")
    val chatId: Long,
    @Column("user_id")
    val userId: Long,
    val bucket: String,
    @Column("object_key")
    val objectKey: String,
    @Column("original_filename")
    val originalFilename: String,
    @Column("content_type")
    val contentType: String,
    @Column("size_bytes")
    val size: Long,
    @Column("upload_status")
    val uploadStatus: FileStatus? = FileStatus.PENDING,
)
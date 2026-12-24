package ru.itpark.websocketchat.infrastructure.s3.service

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.reactor.awaitSingleOrNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.ContentDisposition
import org.springframework.stereotype.Service
import ru.itpark.websocketchat.presentation.files.dto.commands.CreateUploadLinkCommand
import ru.itpark.websocketchat.presentation.files.dto.commands.UploadFileCommand
import ru.itpark.websocketchat.presentation.files.dto.responses.UploadFileResponse
import software.amazon.awssdk.core.ResponseInputStream
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.GetObjectResponse
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.S3Exception
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.time.Duration
import java.util.UUID

@Service
class S3Service(
    private val s3Client: S3Client,
    private val s3Presigner: S3Presigner,

    @Value("\${app.s3.bucket}")
    private val bucketName: String,
) {

    init {
        require(bucketName.isNotBlank()) {
            "S3 bucket name must not be blank"
        }
    }

    suspend fun upload(
        uploadFileCommand: UploadFileCommand,
        userId: Long
    ): UploadFileResponse {

        val filename = uploadFileCommand.file.filename()

        val objectKey = getObjectKey(
            uploadFileCommand.chatId,
            getExtension(filename)
        )

        return withContext(Dispatchers.IO) {

            val tempFile = Files.createTempFile(
                "upload-",
                ".tmp"
            )

            try {
                uploadFileCommand.file
                    .transferTo(tempFile)
                    .awaitSingleOrNull()

                val contentType =
                    uploadFileCommand.file.headers()
                        .contentType?.toString()
                        ?: "application/octet-stream"

                val size = Files.size(tempFile)

                val request = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(objectKey)
                    .contentType(contentType)
                    .contentLength(size)
                    .build()

                s3Client.putObject(
                    request,
                    RequestBody.fromFile(tempFile)
                )

                UploadFileResponse(
                    uploadFileCommand.chatId,
                    userId,
                    uploadFileCommand.messageId,
                    bucketName,
                    filename,
                    objectKey,
                    contentType,
                    size
                )

            } finally {
                withContext(NonCancellable) {
                    Files.deleteIfExists(tempFile)
                }
            }
        }
    }

    suspend fun downloadFile(
        objectKey: String,
    ): ResponseInputStream<GetObjectResponse> {

        validateObjectKey(objectKey)

        return withContext(Dispatchers.IO) {
            s3Client.getObject {
                it.bucket(bucketName)
                    .key(objectKey)
            }
        }
    }

    fun getDownloadLink(
        objectKey: String,
        filename: String
    ): String {

        validateObjectKey(objectKey)

        require(filename.none { it.isISOControl() }) {
            "Invalid filename"
        }

        val contentDisposition = ContentDisposition
            .attachment()
            .filename(filename, StandardCharsets.UTF_8)
            .build()
            .toString()

        val fileRequest = GetObjectRequest.builder()
            .key(objectKey)
            .bucket(bucketName)
            .responseContentDisposition(contentDisposition)
            .build()

        val presignRequest = GetObjectPresignRequest.builder()
            .getObjectRequest(fileRequest)
            .signatureDuration(PRESIGN_DURATION)
            .build()

        return s3Presigner
            .presignGetObject(presignRequest)
            .url()
            .toString()
    }

    fun getUploadLink(
        createUploadLinkCommand: CreateUploadLinkCommand
    ): Map<String, String> {

        require(createUploadLinkCommand.size >= 0) {
            "Invalid file size"
        }

        val extension = getExtension(
            createUploadLinkCommand.originalFilename
        )

        val objectKey = getObjectKey(
            createUploadLinkCommand.chatId,
            extension
        )

        val putObjectRequest = PutObjectRequest.builder()
            .key(objectKey)
            .bucket(bucketName)
            .contentType(createUploadLinkCommand.contentType)
            .contentLength(createUploadLinkCommand.size)
            .build()

        val presignPutObjectRequest =
            PutObjectPresignRequest.builder()
                .putObjectRequest(putObjectRequest)
                .signatureDuration(PRESIGN_DURATION)
                .build()

        return mapOf(
            "objectKey" to objectKey,
            "url" to s3Presigner
                .presignPutObject(presignPutObjectRequest)
                .url()
                .toString()
        )
    }

    suspend fun objectExists(
        objectKey: String
    ): Boolean {

        validateObjectKey(objectKey)

        return withContext(Dispatchers.IO) {
            try {
                s3Client.headObject {
                    it.bucket(bucketName)
                        .key(objectKey)
                }

                true

            } catch (exception: S3Exception) {
                if (exception.statusCode() == 404) {
                    false
                } else {
                    throw exception
                }
            }
        }
    }

    suspend fun deleteObject(objectKey: String) {
        validateObjectKey(objectKey)

        withContext(Dispatchers.IO) {
            s3Client.deleteObject {
                it.bucket(bucketName)
                    .key(objectKey)
            }
        }
    }

    private fun validateObjectKey(objectKey: String) {
        require(
            objectKey.startsWith("chats/") &&
                    objectKey.length > "chats/".length &&
                    objectKey.none { it.isISOControl() }
        ) {
            "Invalid S3 object key"
        }
    }

    private fun getObjectKey(
        chatId: Long,
        extension: String
    ): String {

        require(chatId > 0) {
            "Invalid chat ID"
        }

        val suffix = if (extension.isNotEmpty()) {
            ".$extension"
        } else {
            ""
        }

        return "chats/$chatId/${UUID.randomUUID()}$suffix"
    }

    private fun getExtension(filename: String): String {

        val extension = filename.substringAfterLast('.', "")

        return extension.takeIf {
            it.matches(EXTENSION_PATTERN)
        } ?: ""
    }

    companion object {
        private val PRESIGN_DURATION = Duration.ofMinutes(5)

        private val EXTENSION_PATTERN =
            Regex("[a-zA-Z0-9]{1,16}")
    }
}
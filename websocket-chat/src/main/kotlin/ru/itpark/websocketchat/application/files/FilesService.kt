
package ru.itpark.websocketchat.application.files

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException
import ru.itpark.websocketchat.application.chat_participant.ChatParticipantService
import ru.itpark.websocketchat.application.files.mapper.FilesMapper
import ru.itpark.websocketchat.application.user.service.UserService
import ru.itpark.websocketchat.domain.files.FilesMetadata
import ru.itpark.websocketchat.domain.files.enums.FileStatus
import ru.itpark.websocketchat.domain.message.Message
import ru.itpark.websocketchat.infrastructure.repo.FilesMetadataRepo
import ru.itpark.websocketchat.infrastructure.repo.MessageRepo
import ru.itpark.websocketchat.infrastructure.s3.service.S3Service
import ru.itpark.websocketchat.infrastructure.unleash.UnleashService
import ru.itpark.websocketchat.presentation.files.dto.commands.CreateUploadLinkCommand
import ru.itpark.websocketchat.presentation.files.dto.commands.UploadFileCommand
import ru.itpark.websocketchat.presentation.files.dto.responses.DownloadFileResult
import ru.itpark.websocketchat.presentation.files.dto.responses.PresignedUploadUrlResponse
import ru.itpark.websocketchat.presentation.files.dto.responses.UploadFileResponse
import ru.itpark.websocketchat.presentation.files.exceptions.FileNotFoundException
import software.amazon.awssdk.core.ResponseInputStream
import software.amazon.awssdk.services.s3.model.GetObjectResponse

@Service
class FilesService(
    private val minioService: S3Service,
    private val filesMapper: FilesMapper,
    private val repo: FilesMetadataRepo,
    private val messageRepo: MessageRepo,
    private val unleashService: UnleashService,
    private val chatParticipantService: ChatParticipantService,
    private val userService: UserService,

    @Value("\${app.s3.bucket}")
    private val bucketName: String,
) {

    private val logger = LoggerFactory.getLogger(FilesService::class.java)

    // ---------------------------------------------------------
    // Загрузка файла прямая
    // ---------------------------------------------------------

    suspend fun upload(
        command: UploadFileCommand,
        username: String,
    ): UploadFileResponse {

        ensureUploadEnabled()

        val userId = resolveUserId(username)

        validateChatAccess(userId, command.chatId)

        validateMessageAuthor(
            userId = userId,
            chatId = command.chatId,
            messageId = command.messageId,
        )

        val response = minioService.upload(command, userId)

        val metadata = filesMapper.toFilesMetadata(response)

        try {
            repo.save(metadata)
        } catch (databaseException: Exception) {

            try {
                minioService.deleteObject(response.objectKey)
            } catch (cleanupException: Exception) {
                databaseException.addSuppressed(cleanupException)

                logger.error(
                    "Failed to delete S3 object after metadata persistence failure: {}",
                    response.objectKey,
                    cleanupException
                )
            }

            throw databaseException
        }

        logger.info(
            "File uploaded successfully: objectKey={}, userId={}, chatId={}",
            response.objectKey,
            userId,
            command.chatId
        )

        return response
    }

    // ---------------------------------------------------------
    // Получение
    // ---------------------------------------------------------

    suspend fun download(
        key: String,
        username: String,
    ): DownloadFileResult {

        val metadata = getFilesMetadata(key)

        val userId = resolveUserId(username)

        validateChatAccess(userId, metadata.chatId)

        validateUploaded(metadata)

        val stream: ResponseInputStream<GetObjectResponse> =
            minioService.downloadFile(metadata.objectKey)

        return DownloadFileResult(
            stream,
            metadata.originalFilename,
            metadata.contentType,
            metadata.size,
        )
    }

    // ---------------------------------------------------------
    // Получение по ссылке
    // ---------------------------------------------------------

    suspend fun getDownloadLink(
        key: String,
        username: String,
    ): String {

        val metadata = getFilesMetadata(key)

        val userId = resolveUserId(username)

        validateChatAccess(userId, metadata.chatId)

        validateUploaded(metadata)

        return minioService.getDownloadLink(
            metadata.objectKey,
            metadata.originalFilename,
        )
    }

    // ---------------------------------------------------------
    // Загрузка по ссылке
    // ---------------------------------------------------------

    suspend fun getUploadLink(
        command: CreateUploadLinkCommand,
        username: String,
    ): PresignedUploadUrlResponse {

        ensureUploadEnabled()

        require(command.size > 0) {
            "File size must be greater than zero"
        }

        require(command.originalFilename.isNotBlank()) {
            "Original filename must not be blank"
        }

        require(command.contentType.isNotBlank()) {
            "Content type must not be blank"
        }

        val userId = resolveUserId(username)

        validateChatAccess(userId, command.chatId)

        validateMessageAuthor(
            userId = userId,
            chatId = command.chatId,
            messageId = command.messageId,
        )

        val uploadLink = minioService.getUploadLink(command)

        val objectKey = requireNotNull(uploadLink["objectKey"]) {
            "S3 object key was not generated"
        }

        val uploadUrl = requireNotNull(uploadLink["url"]) {
            "Presigned upload URL was not generated"
        }

        val saved = repo.save(
            FilesMetadata(
                id = null,
                messageId = command.messageId,
                chatId = command.chatId,
                userId = userId,
                bucket = bucketName,
                objectKey = objectKey,
                originalFilename = command.originalFilename,
                contentType = command.contentType,
                size = command.size,
                uploadStatus = FileStatus.PENDING,
            )
        )

        return PresignedUploadUrlResponse(
            fileId = requireNotNull(saved.id) {
                "Saved file metadata ID was not generated"
            },
            bucket = bucketName,
            objectKey = objectKey,
            uploadUrl = uploadUrl,
            expiresInSeconds = 300,
        )
    }

    // ---------------------------------------------------------
    // Подтверждение загрузки
    // ---------------------------------------------------------

    suspend fun confirmUpload(
        fileId: Long,
        username: String,
    ) {

        val metadata = repo.findById(fileId)
            ?: throw FileNotFoundException(
                "Files metadata with id=$fileId not found"
            )

        val userId = resolveUserId(username)

        if (metadata.userId != userId) {
            throw ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Only upload owner can confirm the file"
            )
        }

        validateChatAccess(userId, metadata.chatId)

        if (metadata.uploadStatus != FileStatus.PENDING) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "File is not in PENDING state"
            )
        }

        val exists = minioService.objectExists(metadata.objectKey)

        if (!exists) {
            throw FileNotFoundException(
                "File not found in storage: ${metadata.objectKey}"
            )
        }

        val updatedRows = repo.markUploaded(
            fileId = fileId,
            userId = userId,
        )

        if (updatedRows != 1) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "File upload was already confirmed or changed concurrently"
            )
        }

        logger.info(
            "File upload confirmed: fileId={}, userId={}",
            fileId,
            userId
        )
    }

    // ---------------------------------------------------------
    // Очистка зависших файлов
    // ---------------------------------------------------------

    suspend fun cleanupPendingUploads() {
        repo.cleanupPendingUploads()
    }

    // ---------------------------------------------------------
    // Служебные методы
    // ---------------------------------------------------------

    private suspend fun resolveUserId(username: String): Long {
        return userService.findByUsername(username).id
    }

    private suspend fun validateChatAccess(
        userId: Long,
        chatId: Long,
    ) {

        if (!chatParticipantService.isUserInChat(userId, chatId)) {
            throw ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "User is not a participant of this chat"
            )
        }
    }

    private suspend fun validateMessageAuthor(
        userId: Long,
        chatId: Long,
        messageId: Long,
    ) {

        val message: Message = messageRepo.findById(messageId)
            ?: throw FileNotFoundException(
                "Message with id=$messageId not found"
            )

        if (
            message.chatId != chatId ||
            message.senderId != userId
        ) {
            throw ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "File can only be attached to your own message in this chat"
            )
        }
    }

    private suspend fun getFilesMetadata(key: String): FilesMetadata {
        return repo.findByObjectKey(key)
            ?: throw FileNotFoundException("File not found")
    }

    private fun validateUploaded(metadata: FilesMetadata) {
        if (metadata.uploadStatus != FileStatus.UPLOADED) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "File is not available for download"
            )
        }
    }

    private fun ensureUploadEnabled() {
        if (!unleashService.isChatFileUploadEnabled()) {
            throw ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "File upload feature is disabled"
            )
        }
    }
}

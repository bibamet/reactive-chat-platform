package ru.itpark.websocketchat.presentation.files

import org.apache.hc.core5.http.HttpHeaders
import org.springframework.core.io.InputStreamResource
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import ru.itpark.websocketchat.application.files.FilesService
import ru.itpark.websocketchat.presentation.files.dto.commands.CreateUploadLinkCommand
import ru.itpark.websocketchat.presentation.files.dto.commands.UploadFileCommand
import ru.itpark.websocketchat.presentation.files.dto.responses.DownloadFileResult
import ru.itpark.websocketchat.presentation.files.dto.responses.PresignedUploadUrlResponse
import ru.itpark.websocketchat.presentation.files.dto.responses.UploadFileResponse

@RestController
@RequestMapping("/files")
@CrossOrigin(origins = ["*"])
class FilesController(
    private val filesService: FilesService,
) {

    @PostMapping(consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    suspend fun uploadFile(@AuthenticationPrincipal jwt: Jwt, @ModelAttribute uploadFileCommand: UploadFileCommand): UploadFileResponse {
        return filesService.upload(uploadFileCommand, getUserName(jwt))
    }

    @GetMapping("/download")
    suspend fun downloadFile(@AuthenticationPrincipal jwt: Jwt, @RequestParam key: String): ResponseEntity<InputStreamResource> {
        val downloadFileResult: DownloadFileResult = filesService.download(key, getUserName(jwt))

        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(downloadFileResult.contentType))
            .contentLength(downloadFileResult.size)
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                """attachment; filename="${downloadFileResult.originalFilename}""""
            )
            .body(InputStreamResource(downloadFileResult.stream))

    }

    @GetMapping("/downloadLink")
    suspend fun getDownloadLink(@AuthenticationPrincipal jwt: Jwt, @RequestParam key: String): ResponseEntity<String> {
        return ResponseEntity.ok()
            .body(filesService.getDownloadLink(key, getUserName(jwt)))
    }

    @PostMapping("/upload-link")
    suspend fun getUploadLink(@AuthenticationPrincipal jwt: Jwt, @RequestBody createUploadLinkCommand: CreateUploadLinkCommand): PresignedUploadUrlResponse {
        val uploadLinkResponse = filesService.getUploadLink(createUploadLinkCommand, getUserName(jwt))
        return uploadLinkResponse
    }

    @PostMapping("{fileId}/confirm-upload")
    suspend fun confirmUpload(@AuthenticationPrincipal jwt: Jwt, @PathVariable("fileId") fileId: Long) : ResponseEntity<Void> {
        filesService.confirmUpload(fileId, getUserName(jwt))
        return ResponseEntity.noContent().build()
    }

    private fun getUserName(jwt: Jwt): String {

        return jwt.getClaimAsString("preferred_username")
            ?.takeIf { it.isNotBlank() }
            ?: throw ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "JWT preferred username is not set"
            )

    }

}
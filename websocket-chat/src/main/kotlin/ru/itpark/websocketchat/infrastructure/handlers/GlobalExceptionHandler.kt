package ru.itpark.websocketchat.infrastructure.handlers

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.AccessDeniedException
import org.springframework.web.ErrorResponse
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.ExceptionHandler
import software.amazon.awssdk.services.s3.model.BucketAlreadyExistsException

@ControllerAdvice
class GlobalExceptionHandler {

    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleIllegalArgument(
        exception: IllegalArgumentException
    ): ResponseEntity<String> =
        ResponseEntity
            .badRequest()
            .body(exception.message ?: "Invalid request")

    @ExceptionHandler(AccessDeniedException::class)
    fun handleAccessDenied(
        exception: AccessDeniedException
    ): ResponseEntity<String> =
        ResponseEntity
            .status(HttpStatus.FORBIDDEN)
            .body("Access denied")

    @ExceptionHandler(BucketAlreadyExistsException::class)
    fun handleBucketAlreadyExists(
        exception: BucketAlreadyExistsException
    ): ResponseEntity<String> =
        ResponseEntity
            .status(HttpStatus.CONFLICT)
            .body("Bucket already exists")

    @ExceptionHandler(Exception::class)
    fun handleException(
        exception: Exception
    ): ResponseEntity<String> {

        if (exception is ErrorResponse) {
            return ResponseEntity
                .status(exception.statusCode)
                .headers(exception.headers)
                .body(exception.body.detail ?: "Request failed")
        }

        log.error("Unexpected request processing error", exception)

        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body("Internal server error")
    }
}

package ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ResponseEntity
import org.springframework.security.access.AccessDeniedException
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.ServerWebInputException
import reactor.core.publisher.Mono
import ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions.contracts.ChatNotFoundException
import ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions.contracts.CustomUserNotFoundException
import ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions.contracts.DownstreamTimeoutException
import ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions.contracts.DownstreamUnavailableException
import ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions.contracts.UserIsNotParticipant

@ControllerAdvice
class GlobalExceptionHandler {

    private val logger =
        LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    @ExceptionHandler(ChatNotFoundException::class)
    fun handleException(e: ChatNotFoundException): ResponseEntity<String> {
        return buildResponse(
            e.message ?: "Chat not found",
            HttpStatus.NOT_FOUND
        )
    }

    @ExceptionHandler(CustomUserNotFoundException::class)
    fun handleException(e: CustomUserNotFoundException): ResponseEntity<String> {
        return buildResponse(
            e.message ?: "User not found",
            HttpStatus.NOT_FOUND
        )
    }

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleException(e: IllegalArgumentException): ResponseEntity<String> {
        return buildResponse(
            "Invalid request",
            HttpStatus.BAD_REQUEST
        )
    }

    @ExceptionHandler(DownstreamTimeoutException::class)
    fun handleException(e: DownstreamTimeoutException): ResponseEntity<String> {
        return buildResponse(
            "Downstream service timeout",
            HttpStatus.GATEWAY_TIMEOUT
        )
    }

    @ExceptionHandler(DownstreamUnavailableException::class)
    fun handleException(e: DownstreamUnavailableException): ResponseEntity<String> {
        return buildResponse(
            "Downstream service unavailable",
            HttpStatus.SERVICE_UNAVAILABLE
        )
    }

    @ExceptionHandler(AccessDeniedException::class)
    fun handleException(e: AccessDeniedException): ResponseEntity<String> {
        return buildResponse(
            "Access denied",
            HttpStatus.FORBIDDEN
        )
    }

    @ExceptionHandler(UserIsNotParticipant::class)
    fun handleException(e: UserIsNotParticipant): ResponseEntity<String> {
        return buildResponse(
            "User is not a chat participant",
            HttpStatus.FORBIDDEN
        )
    }

    @ExceptionHandler(ServerWebInputException::class)
    fun handleServerWebInputException(
        ex: ServerWebInputException,
        exchange: ServerWebExchange
    ): Mono<ResponseEntity<String>> {

        logger.warn(
            "Bad request. path={}, method={}",
            exchange.request.path.value(),
            exchange.request.method
        )

        return Mono.just(
            buildResponse(
                "Bad request",
                HttpStatus.BAD_REQUEST
            )
        )
    }

    @ExceptionHandler(ResponseStatusException::class)
    fun handleResponseStatusException(
        e: ResponseStatusException
    ): ResponseEntity<String> {

        val status = e.statusCode

        if (status.is5xxServerError) {
            logger.error("HTTP server error", e)
        }

        val message = HttpStatus.resolve(status.value())
            ?.reasonPhrase ?: "HTTP error"

        return ResponseEntity
            .status(status)
            .headers(e.headers)
            .body(message)
    }

    @ExceptionHandler(Exception::class)
    fun handleException(e: Exception): ResponseEntity<String> {

        logger.error("Unhandled exception", e)

        return buildResponse(
            "Internal server error",
            HttpStatus.INTERNAL_SERVER_ERROR
        )
    }

    private fun buildResponse(
        msg: String,
        status: HttpStatusCode
    ): ResponseEntity<String> {
        return ResponseEntity(msg, status)
    }
}

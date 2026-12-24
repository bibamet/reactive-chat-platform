package ru.itpark.websocketchat.presentation.chat

import lombok.extern.slf4j.Slf4j
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.web.bind.annotation.*
import ru.itpark.websocketchat.application.chat.ChatService
import ru.itpark.websocketchat.domain.chat.dto.commands.CreateChatCommand
import ru.itpark.websocketchat.domain.chat.dto.responses.ChatResponse
import ru.itpark.websocketchat.domain.user.User
import kotlin.math.log

@RestController
@RequestMapping("/chats")
@CrossOrigin(origins = ["*"])
class ChatController(
    private val chatService: ChatService,
) {

    private val logger: Logger = LoggerFactory.getLogger(ChatController::class.java)

    @PostMapping
    @PreAuthorize("hasRole('USER')")
    suspend fun createChat(chat: CreateChatCommand, @AuthenticationPrincipal user: User): ChatResponse {

        return if (chat.createdBy == user.id) chatService.createChat(chat)
        else throw AccessDeniedException("The user sending the request must be the one creating the chat")

    }

    @GetMapping
    @PreAuthorize("hasRole('USER')")
    suspend fun getChat(@AuthenticationPrincipal user: User, userId: Long): List<ChatResponse> {

        return if (userId == user.id) chatService.getChatsByUserId(userId)
        else throw AccessDeniedException("The user sending the request must be the one accessing the chats")

    }

    @GetMapping("/test")
    @PreAuthorize("hasRole('ADMIN')")
    suspend fun test(@AuthenticationPrincipal user: Jwt): String {
        logger.info("The user has type of ${user::class.java}")
//        user.
//        logger.info("User is ${(user.principal as OidcUser).subject}")
        return "this is a test admin"
    }
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('USER')")
    suspend fun getChatById(@AuthenticationPrincipal user: Jwt, @PathVariable id: Long): ChatResponse? {
        return null
        // TODO: написать метод по получению чата по ID
    }

}
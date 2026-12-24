package ru.itpark.oauth2loginkeycloak.presentation.auth

import kotlinx.coroutines.flow.Flow
import org.springframework.http.MediaType
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import ru.itpark.oauth2loginkeycloak.infrastructure.grpc.client.ChatGrpcClientService
import ru.itpark.oauth2loginkeycloak.infrastructure.grpc.dto.ChatMessageDto
import ru.itpark.oauth2loginkeycloak.infrastructure.grpc.dto.ChatResponseDto

@RestController
@RequestMapping("/chats")
class ChatController(
    private val chatService: ChatGrpcClientService,
) {

    @GetMapping("/{id}")
    suspend fun getChatById(
        @RegisteredOAuth2AuthorizedClient("keycloak-oidc") user: OAuth2AuthorizedClient,
        @PathVariable id: Long,
    ): ChatResponseDto {
        return chatService.getChatById(id, user.accessToken.tokenValue)
    }

    @GetMapping("/{id}/messages", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    suspend fun getChatMessages(
        @PathVariable id: Long,
        @RegisteredOAuth2AuthorizedClient("keycloak-oidc") user: OAuth2AuthorizedClient,
        ): Flow<ChatMessageDto> {
        return chatService.getChatMessages(id, user.accessToken.tokenValue)
    }

}
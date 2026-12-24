package ru.itpark.oauth2loginkeycloak.presentation.auth

import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import ru.itpark.oauth2loginkeycloak.domain.appuser.AppUser
import ru.itpark.oauth2loginkeycloak.infrastructure.redis.UserCache
import ru.itpark.oauth2loginkeycloak.infrastructure.repo.AppUserRepo

@RestController
@RequestMapping("/bff")
class BffController(
    private val oauth2WebClient: WebClient,
    private val cache: UserCache,
    private val appUserRepo: AppUserRepo,
) {

    @GetMapping("/me")
    @ResponseBody
    fun me(@AuthenticationPrincipal user: OidcUser): Map<String, Any> {
        return mapOf(
            "sub" to user.subject,
            "email" to user.email,
            "claims" to user.claims
        )
    }

    @GetMapping("/chat/rooms")
    @ResponseBody
    fun rooms(): Mono<Any> {

        return Mono.create<Any> {
            "Hello"
        }

    }

    @GetMapping("/me/profile")
    fun profile(authentication: Authentication): Mono<ResponseEntity<AppUser>> {

        val oAuth2AuthenticationToken = authentication as? OAuth2AuthenticationToken

        return if (oAuth2AuthenticationToken != null && oAuth2AuthenticationToken.principal is OidcUser) {
            val oidcUser = oAuth2AuthenticationToken.principal as OidcUser
            val clientRegistrationId = oAuth2AuthenticationToken.authorizedClientRegistrationId
            println("before invocation the cash")
            cache.get(clientRegistrationId, oidcUser.subject)
                .switchIfEmpty(
                    appUserRepo.findByProviderAndProviderUserId(clientRegistrationId, oidcUser.subject)
                        .flatMap { appUser ->
                            println("We are situated in a cash")
                            cache.put(clientRegistrationId, oidcUser.subject, appUser).thenReturn(appUser)
                        }
                ).map { appUser ->
                    ResponseEntity.ok(appUser)
                }

        } else {
            Mono.just(ResponseEntity.notFound().build())
        }
    }

}
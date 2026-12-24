package ru.itpark.oauth2loginkeycloak.presentation.auth

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.ResponseEntity
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient
import org.springframework.security.oauth2.client.ReactiveOAuth2AuthorizedClientManager
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.toEntity
import reactor.core.publisher.Mono

@RestController
class AuthController(
    private val mgr: ReactiveOAuth2AuthorizedClientManager,
    private val oauth2WebClient: WebClient,
    @Value("\${spring.r2dbc.url}")
    private val url: String,
) {

    @GetMapping("/{id:\\d+}")
    fun home(@PathVariable(required = false) id: Long): String {
        println("URL is $url")
        return """
        <html>
          <body>
            <h3>Keycloak OAuth2 Login (WebFlux)</h3>
            <a href="/oauth2/authorization/keycloak-oidc">Login with Keycloak</a>
            <br/><br/>
            <a href="/me">/me</a> | <a href="/admin/panel">/admin/panel</a> | <a href="/logout">logout</a>
            <a href="/test" style="display:block">Test link</a>
            <a href="/chats/$id" style="display:block">Get chat info</a>
            <a href="/chats/$id/messages" style="display:block">Get messages</a>
          </body>
        </html>
    """.trimIndent()
    }

    @GetMapping("/me")
    fun me(
        @AuthenticationPrincipal user: OidcUser,
        @RegisteredOAuth2AuthorizedClient("keycloak-oidc") authUser: OAuth2AuthorizedClient,
    ): Map<String, Any?> = mapOf(
        "sub" to user.subject,
        "email" to user.email,
        "name" to user.fullName,
        "authorities" to user.authorities.map(GrantedAuthority::getAuthority),
        "id_token" to user.idToken?.tokenValue,
        "claims" to user.claims
    )

    @GetMapping("/admin/panel")
    fun adminOnly(@AuthenticationPrincipal user: Any) = "Welcome, admin!"

    @GetMapping("/test")
    fun test(): Mono<ResponseEntity<String>> {

//        val request = OAuth2AuthorizeRequest
//            .withClientRegistrationId("keycloak-oidc")
//            .principal("fbe47232-ab02-46ec-8b53-53041297edff")
//            .build()
//
//        val authorize: OAuth2AuthorizedClient = mgr.authorize(request).awaitSingle()
//        println("authorize: $authorize")

        return oauth2WebClient.get()
            .uri("http://app:8082/chats/test")
            .exchangeToMono { response ->
                response.toEntity<String>()
            }
//            .retrieve()
//            .onStatus({ it.is4xxClientError }, { it.createException().flatMap { Mono.error(it) } })
//            .bodyToMono(String::class.java)
//            { response ->
//                response.toEntity(String::class.java)
//            }

    }

}
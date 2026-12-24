package ru.itpark.oauth2loginkeycloak.infrastructure.security

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.web.server.OidcBackChannelServerLogoutHandler
import org.springframework.security.config.web.server.ServerHttpSecurity
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper
import org.springframework.security.oauth2.client.*
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.oauth2.client.oidc.server.session.ReactiveOidcSessionRegistry
import org.springframework.security.oauth2.client.oidc.userinfo.OidcReactiveOAuth2UserService
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest
import org.springframework.security.oauth2.client.oidc.web.server.logout.OidcClientInitiatedServerLogoutSuccessHandler
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository
import org.springframework.security.oauth2.client.userinfo.ReactiveOAuth2UserService
import org.springframework.security.oauth2.client.web.DefaultReactiveOAuth2AuthorizedClientManager
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers
import org.springframework.security.oauth2.client.web.reactive.function.client.ServerOAuth2AuthorizedClientExchangeFilterFunction
import org.springframework.security.oauth2.client.web.server.AuthenticatedPrincipalServerOAuth2AuthorizedClientRepository
import org.springframework.security.oauth2.client.web.server.DefaultServerOAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.client.web.server.ServerOAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.client.web.server.ServerOAuth2AuthorizedClientRepository
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder
import org.springframework.security.web.server.SecurityWebFilterChain
import org.springframework.security.web.server.authentication.logout.ServerLogoutSuccessHandler
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.reactive.CorsConfigurationSource
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import ru.itpark.oauth2loginkeycloak.application.appuser.service.UpsertUserService
import ru.itpark.oauth2loginkeycloak.infrastructure.redis.RefreshTokenAwareProvider
import ru.itpark.oauth2loginkeycloak.infrastructure.redis.RefreshTokenBlacklistService

@Configuration
class SecurityConfig(
    private val repo: ReactiveClientRegistrationRepository,
    private val decoder: NimbusReactiveJwtDecoder,
    private val upsertService: UpsertUserService,
    private val corsProperties: CorsProps,
    private val customProvider: RefreshTokenAwareProvider,
    private val customReactiveOidcSessionRegistry: CustomReactiveOidcSessionRegistry,
    private val blacklistService: RefreshTokenBlacklistService,
    private val authorizedClientService: ReactiveOAuth2AuthorizedClientService,
) {

    @Bean
    fun securityWebFilterChain(http: ServerHttpSecurity): SecurityWebFilterChain {

        return http
            .csrf { it.disable() }
            .cors { }
            .authorizeExchange {
                it.pathMatchers(
                    "/actuator/health",
                    "/actuator/health/**",
                    "/",
                    "/public/**",
                    "/health",
                    "/public/**",
                    "/logout",
                    "/logout/**",
                )
                    .permitAll()
                it.anyExchange().authenticated()
            }
            .oauth2Login { oauth ->
                oauth.authorizationRequestResolver(authorizationRequestResolver(repo))
                oauth.oidcSessionRegistry(customReactiveOidcSessionRegistry)
            }
            .logout {
                it.logoutUrl("/logout")
                it.logoutSuccessHandler(logoutSuccessHandler(authorizedClientService))
            }
            .oidcLogout {
                it.backChannel { spec ->
                    spec.logoutHandler(oidcLogoutHandler(customReactiveOidcSessionRegistry))
                }
            }
            .build()
    }

    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {

        val config = CorsConfiguration().apply {
            allowedOriginPatterns = listOf("*")
//            allowedOrigins = corsProperties.allowedOrigins
            allowedMethods = listOf("GET", "POST", "PUT", "DELETE")
            allowedHeaders = listOf("*")
            allowCredentials = true
            maxAge = 3600L
        }
        val source = UrlBasedCorsConfigurationSource()
        source.registerCorsConfiguration("/**", config)
        return source

    }

    @ConfigurationProperties(prefix = "app.cors")
    data class CorsProps(
        var allowedOrigins: List<String> = listOf(
            "http://localhost:5173",
            "http://localhost:8085",
            "http://127.0.0.1:8085",
            "http://keycloak-login:8084",
            "http://bff-keycloak-service:8085",
        ),
    )

    @EnableConfigurationProperties(CorsProps::class)
    @Configuration
    class PropsConfig

    @Bean
    fun authoritiesMapper(): GrantedAuthoritiesMapper = GrantedAuthoritiesMapper { authorities ->
        val result: MutableSet<GrantedAuthority> = mutableSetOf()

        authorities.forEach { authority ->
            result.add(authority)
            if (authority is OidcUserAuthority) {
                val claims = authority.userInfo?.claims ?: authority.idToken.claims

                val realmAccess = claims["realm_access"] as? Map<*, *> ?: emptyMap<String, Any>()
                val realmRoles = realmAccess["roles"] as? Collection<*> ?: emptyList<Any>()

                realmRoles.forEach { role ->
                    val roleName = role?.toString()?.trim().orEmpty()
                    if (roleName.isNotEmpty()) {
                        result.add(GrantedAuthority { "ROLE_$roleName" })
                    }
                }

            }
        }
        result
    }

    @Bean
    fun authorizationRequestResolver(
        clientRegistrationRepository: ReactiveClientRegistrationRepository,
    ): ServerOAuth2AuthorizationRequestResolver {

        val resolver =
            DefaultServerOAuth2AuthorizationRequestResolver(clientRegistrationRepository)

        resolver.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce())
        return resolver
    }

    @Bean
    fun oidcUserService(): ReactiveOAuth2UserService<OidcUserRequest, OidcUser> {

        val delegate = OidcReactiveOAuth2UserService()

        return ReactiveOAuth2UserService<OidcUserRequest, OidcUser> { userRequest ->

            delegate.loadUser(userRequest)
                .flatMap { oidcUser ->

                    decoder.decode(userRequest.accessToken.tokenValue)
                        .flatMap { jwt ->

                            val claims = jwt.claims
                            val name = claims["name"]?.toString()
                            val email = claims["email"]?.toString()
                            val sub = claims["sub"]?.toString()
                            val picture = claims["picture"]?.toString()

                            upsertService.upsertUser(
                                userRequest.clientRegistration.registrationId,
                                sub = sub!!,
                                name = name,
                                picture = picture,
                                email = email
                            ).map { saved ->

                                val roles =
                                    ((claims["realm_access"] as? Map<*, *>)?.get("roles") as MutableCollection<String>)
                                        .map { GrantedAuthority { "ROLE_$it" } }
                                        .toCollection(mutableSetOf())

                                val strings: Collection<String> = (claims["resource_access"] as? Map<*, *>)
                                    ?.values?.flatMap { (it as Map<*, *>).values }
                                    ?.flatMap { it as Collection<String> } as Collection<String>

                                roles.addAll(strings.map { GrantedAuthority { "ROLE_$it" } }
                                    .toCollection(mutableSetOf()))

                                roles += oidcUser.authorities
                                roles += GrantedAuthority { "ROLE_${saved.role}" }
                                roles
                            }
                        }.map { roles ->
                            DefaultOidcUser(roles, oidcUser.idToken, oidcUser.userInfo, "sub")
                        }

                }
        }

    }

    @Bean
    fun logoutSuccessHandler(
        authorizedClientService: ReactiveOAuth2AuthorizedClientService,
    ): ServerLogoutSuccessHandler {
        val delegate = OidcClientInitiatedServerLogoutSuccessHandler(repo).apply {
            setPostLogoutRedirectUri("{baseUrl}/")
        }

        return ServerLogoutSuccessHandler { exchange, authentication ->

            val authenticationToken = authentication as? OAuth2AuthenticationToken

            val blacklist =
                if (authenticationToken != null && authenticationToken.principal is OidcUser) {

                    val oidcUser = authenticationToken.principal as OidcUser
                    val sub = oidcUser.subject
                    val principalName = authenticationToken.name
                    val clientRegistrationId = authenticationToken.authorizedClientRegistrationId

                    authorizedClientService
                        .loadAuthorizedClient<OAuth2AuthorizedClient>(
                            clientRegistrationId,
                            principalName
                        )
                        .onErrorResume { Mono.empty() }
                        .flatMap { authorizedClient ->

                            val tokenValue = authorizedClient.refreshToken?.tokenValue

                            if (tokenValue == null) {
                                Mono.empty()
                            } else {
                                blacklistService.addToBlacklist(clientRegistrationId, sub, tokenValue)
                            }
                        }
                        .onErrorResume { Mono.empty() }
                        .then()
                } else {
                    Mono.empty()
                }


            val sessionCleanUp = exchange.exchange.session
                .flatMap { session ->
                    customReactiveOidcSessionRegistry.removeSessionInformation(session.id).then()
                }
                .onErrorResume { Mono.empty() }

            blacklist
                .then(sessionCleanUp)
                .then(delegate.onLogoutSuccess(exchange, authentication))
        }
    }

    @Bean
    fun authorizedClientRepository(): ServerOAuth2AuthorizedClientRepository {
        return AuthenticatedPrincipalServerOAuth2AuthorizedClientRepository(authorizedClientService)
    }

    @Bean
    fun backgroundAuthorizedClientManager(
        registrations: ReactiveClientRegistrationRepository,
        authorizedClientService: ReactiveOAuth2AuthorizedClientService,
    ): ReactiveOAuth2AuthorizedClientManager {
//        DefaultReactiveOAuth2AuthorizedClientManager(registrations, authorizedClientRepository()).apply {

        val delegate = DelegatingReactiveOAuth2AuthorizedClientProvider(
            customProvider,
            ReactiveOAuth2AuthorizedClientProviderBuilder.builder().authorizationCode().build(),
            ReactiveOAuth2AuthorizedClientProviderBuilder.builder().clientCredentials().build(),
        )

        return AuthorizedClientServiceReactiveOAuth2AuthorizedClientManager(
            registrations,
            authorizedClientService
        ).apply {
            setAuthorizedClientProvider(delegate)
//            setAuthorizedClientProvider(
//                ReactiveOAuth2AuthorizedClientProviderBuilder.builder()
//                    .authorizationCode()
//                    .refreshToken()
//                    .build()
//            )
        }
    }

    @Bean
    fun oauth2WebClient(mgr: ReactiveOAuth2AuthorizedClientManager): WebClient {
        val oauth = ServerOAuth2AuthorizedClientExchangeFilterFunction(mgr)
        oauth.setDefaultOAuth2AuthorizedClient(true) // брать клиента из текущей сессии
        return WebClient.builder().filter(oauth).build()
    }

    @Bean
    fun oidcLogoutHandler(customReactiveOidcSessionRegistry: ReactiveOidcSessionRegistry): OidcBackChannelServerLogoutHandler {
        val logoutHandler = OidcBackChannelServerLogoutHandler(customReactiveOidcSessionRegistry)
        logoutHandler.setSessionCookieName("SESSION")
        return logoutHandler
    }

}

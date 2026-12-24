package ru.itpark.websocketchat.infrastructure.security

import kotlinx.coroutines.reactor.mono
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authentication.ReactiveAuthenticationManager
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.stereotype.Component
import reactor.core.publisher.Mono
import ru.itpark.websocketchat.application.user.service.UserService

@Component
class JwtReactiveAuthenticationManager(
    private val jwtUtils: JwtUtils,
    private val userService: UserService,
) : ReactiveAuthenticationManager {

    override fun authenticate(authentication: Authentication): Mono<Authentication> {

        val accessToken = authentication.principal as String
        return if (jwtUtils.isValidToken(accessToken)) {

            val claims = jwtUtils.getClaims(accessToken)
            val username = claims.subject

            mono {
                val foundedUser = userService.findByUsername(username)

                UsernamePasswordAuthenticationToken(
                    foundedUser,
                    null,
                    foundedUser.authorities
                )
            }

        } else Mono.defer {
            Mono.error(BadCredentialsException("Invalid JWT token"))
        }

    }
}
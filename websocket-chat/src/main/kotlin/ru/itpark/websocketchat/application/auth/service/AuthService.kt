package ru.itpark.websocketchat.application.auth.service

import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.stereotype.Service
import ru.itpark.websocketchat.application.user.service.UserService
import ru.itpark.websocketchat.infrastructure.security.JwtUtils
import ru.itpark.websocketchat.presentation.auth.dto.LoginRequest
import ru.itpark.websocketchat.presentation.auth.dto.LoginResponse
import ru.itpark.websocketchat.presentation.auth.dto.RefreshQuery

@Service
class AuthService(
    private val encoder: BCryptPasswordEncoder,
    private val userService: UserService,
    private val jwtUtils: JwtUtils
) {

    suspend fun login(loginRequest: LoginRequest): LoginResponse {

        val foundUser = userService.findUser(loginRequest.username)
        if (foundUser != null && encoder.matches(loginRequest.password, foundUser.password)) {
            val userResponse = userService.findByUsername(loginRequest.username)
            return LoginResponse(
                accessToken = jwtUtils.generateAccessToken(userResponse),
                refreshToken = jwtUtils.generateRefreshToken(userResponse),
            )
        } else throw BadCredentialsException("Invalid username or password")

    }

    suspend fun refresh(refreshQuery: RefreshQuery): LoginResponse {

        if (jwtUtils.isValidToken(refreshQuery.refreshToken)) {
            val claims = jwtUtils.getClaims(refreshQuery.refreshToken)
            val username = claims.subject

            val foundUser = userService.findByUsername(username)
            val accessToken = jwtUtils.generateAccessToken(foundUser)
            val refreshToken = jwtUtils.generateRefreshToken(foundUser)
            return LoginResponse(accessToken, refreshToken)
        } else throw BadCredentialsException("Invalid refresh token")


    }

}

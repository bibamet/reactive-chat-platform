package ru.itpark.websocketchat.presentation.auth

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import ru.itpark.websocketchat.application.auth.service.AuthService
import ru.itpark.websocketchat.presentation.auth.dto.LoginRequest
import ru.itpark.websocketchat.presentation.auth.dto.LoginResponse
import ru.itpark.websocketchat.presentation.auth.dto.RefreshQuery

@RestController
@RequestMapping("/auth")
@CrossOrigin(value = ["*"])
class AuthController(
    private val authService: AuthService
) {

    @PostMapping("/login")
    @ResponseStatus(HttpStatus.OK)
    suspend fun login(@RequestBody loginRequest: LoginRequest): LoginResponse {
        return authService.login(loginRequest)
    }

    @PostMapping("/refresh")
    @ResponseStatus(HttpStatus.OK)
    suspend fun refreshTokens(@RequestBody refreshQuery: RefreshQuery): LoginResponse {
        return authService.refresh(refreshQuery)
    }

}
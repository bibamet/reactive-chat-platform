package ru.itpark.websocketchat.presentation.user

import org.springframework.web.bind.annotation.*
import ru.itpark.websocketchat.application.user.service.UserService
import ru.itpark.websocketchat.presentation.user.dto.commands.CreateUserCommand
import ru.itpark.websocketchat.presentation.user.dto.responses.UserResponse

@RestController
@RequestMapping("/users")
@CrossOrigin(value = ["*"])
class UserController(
    private val userService: UserService,
) {

    @PostMapping
    suspend fun createUser(@RequestBody createUserCommand: CreateUserCommand): UserResponse {
        return userService.createUser(createUserCommand)
    }

}
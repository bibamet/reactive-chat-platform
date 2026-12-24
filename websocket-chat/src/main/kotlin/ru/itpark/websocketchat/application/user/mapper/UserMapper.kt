package ru.itpark.websocketchat.application.user.mapper

import org.mapstruct.Mapper
import org.mapstruct.Mapping
import ru.itpark.websocketchat.domain.user.User
import ru.itpark.websocketchat.presentation.user.dto.commands.CreateUserCommand
import ru.itpark.websocketchat.presentation.user.dto.responses.UserResponse

@Mapper(componentModel = "spring")
interface UserMapper {

    @Mapping(target = "authorities", ignore = true)
    fun toUserResponse(user: User): UserResponse
    @Mapping(target = "password", ignore = true)
    fun toUser(userResponse: UserResponse): User
    fun toUser(createUserCommand: CreateUserCommand): User

}
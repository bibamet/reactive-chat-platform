package ru.itpark.websocketchat.application.user.service

import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import ru.itpark.websocketchat.application.user.mapper.UserMapper
import ru.itpark.websocketchat.domain.user.User
import ru.itpark.websocketchat.domain.user_role.UserRole
import ru.itpark.websocketchat.presentation.user.dto.responses.UserResponse
import ru.itpark.websocketchat.infrastructure.repo.RoleRepo
import ru.itpark.websocketchat.infrastructure.repo.UserRepo
import ru.itpark.websocketchat.infrastructure.repo.UserRoleRepo
import ru.itpark.websocketchat.presentation.user.dto.commands.CreateUserCommand

@Service
class UserService(
    private val userRepo: UserRepo,
    private val userMapper: UserMapper,
    private val roleRepo: RoleRepo,
    private val encoder: BCryptPasswordEncoder,
    private val userRoleRepo: UserRoleRepo
) {

    suspend fun findByUsername(username: String): UserResponse {
        val user = userRepo.findByUsername(username) ?: throw UsernameNotFoundException("User $username is not found")
        val userResponse = userMapper.toUserResponse(user)
        val foundRoles = roleRepo.findRolesByUserId(userResponse.id)
        return userResponse.copy(authorities = foundRoles.toMutableSet())
    }

    suspend fun findUser(username: String): User? {
        return userRepo.findByUsername(username) ?: throw UsernameNotFoundException("User $username is not found")
    }

    suspend fun createUser(createUserCommand: CreateUserCommand): UserResponse {

        if (userRepo.findByUsername(createUserCommand.username) == null) {

            val copyUser = createUserCommand.copy(password = encoder.encode(createUserCommand.password))

            var user = userMapper.toUser(copyUser)
            val foundRole = roleRepo.findByName("ROLE_USER") ?: throw UsernameNotFoundException("Role \"ROLE_USER\" is not found")

            val savedUser = userRepo.save(user)

            userRoleRepo.save(UserRole(userId = savedUser.id!!, roleId = foundRole.id!!))

            return findByUsername(savedUser.username)

        } else throw UsernameNotFoundException("User ${createUserCommand.username} already exists")

    }
}

package ru.itpark.websocketchat.infrastructure.repo

import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository
import ru.itpark.websocketchat.domain.user.User

@Repository
interface UserRepo: CoroutineCrudRepository<User, Long> {
    suspend fun findByUsername(username: String): User?
}
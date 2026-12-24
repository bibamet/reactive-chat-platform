package ru.itpark.websocketchat.infrastructure.repo

import org.springframework.data.r2dbc.repository.Query
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository
import ru.itpark.websocketchat.domain.user_role.UserRole

@Repository
interface UserRoleRepo: CoroutineCrudRepository<UserRole, Int> {
    @Query("select ur.role_id from users_roles ur where user_id = :userId")
    suspend fun findByUserId(userId: Long): List<Long>
}
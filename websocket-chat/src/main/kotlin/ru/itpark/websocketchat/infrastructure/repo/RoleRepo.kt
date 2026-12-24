package ru.itpark.websocketchat.infrastructure.repo

import org.springframework.data.r2dbc.repository.Query
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository
import ru.itpark.websocketchat.domain.role.Role

@Repository
interface RoleRepo : CoroutineCrudRepository<Role, Long> {
    suspend fun findByName(name: String): Role?
    suspend fun findAllById(ids: List<String>): List<String>?

    @Query(
        """
        select 
            r.id,
            r.name
        from roles r 
            join users_roles ur 
            on ur.role_id = r.id
            where ur.user_id = :userId
            """
    )
    suspend fun findRolesByUserId(userId: Long): List<Role>
}
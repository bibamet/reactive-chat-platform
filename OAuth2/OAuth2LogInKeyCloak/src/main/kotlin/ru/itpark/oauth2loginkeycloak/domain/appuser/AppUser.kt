package ru.itpark.oauth2loginkeycloak.domain.appuser

import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Table
import java.io.Serializable
import java.time.OffsetDateTime

@Table("users")
data class AppUser(
    @Id
    val id: Long? = null,
    val provider: String,
    val providerUserId: String,
    val email: String?,
    val name: String?,
    val pictureUrl: String?,
    val role: String = "ROLE_USER",
    val createdAt: OffsetDateTime? = null,
    val updatedAt: OffsetDateTime? = null,
) : Serializable
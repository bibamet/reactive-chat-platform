package ru.itpark.websocketchat.domain.user

import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Table

@Table("users")
class User(
    @Id val id: Long? = null,
    val username: String,
    val password: String,
)
package ru.itpark.websocketchat.domain.user_role

import org.springframework.data.relational.core.mapping.Column
import org.springframework.data.relational.core.mapping.Table

@Table("users_roles")
class UserRole(
    @Column("user_id")
    val userId: Long,
    @Column("role_id")
    val roleId: Long
) {
}
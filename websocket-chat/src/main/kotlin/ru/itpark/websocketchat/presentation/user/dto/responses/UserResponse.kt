package ru.itpark.websocketchat.presentation.user.dto.responses

import ru.itpark.websocketchat.domain.role.Role

data class UserResponse(
    val id : Long,
    val username : String,
    var authorities: MutableCollection<Role>?
)

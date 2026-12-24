package ru.itpark.websocketchat.domain.role

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Table
import org.springframework.security.core.GrantedAuthority

@Table("roles")
@JsonIgnoreProperties(value = ["authority"])
class Role(
    @Id val id: Long? = null,
    val name: String
) : GrantedAuthority {
    override fun getAuthority(): String {
        return name
    }
}
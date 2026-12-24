package ru.itpark.websocketchat.infrastructure.security

import org.springframework.core.convert.converter.Converter
import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter
import java.util.stream.Collectors
import java.util.stream.Stream

class JwtAuthConverter : Converter<Jwt, AbstractAuthenticationToken> {

    private val delegate = JwtGrantedAuthoritiesConverter()

    override fun convert(jwt: Jwt): AbstractAuthenticationToken {

        val authorities = Stream.concat(
            delegate.convert(jwt)?.stream(),
            extractRoles(jwt).stream()
        )
            .collect(Collectors.toSet())

        return JwtAuthenticationToken(jwt, authorities, jwt.getClaimAsString("sub"))
    }

    private fun extractRoles(jwt: Jwt): Collection<GrantedAuthority> {

        val claims = jwt.claims

        val roles =
            ((claims["realm_access"] as? Map<*, *>)?.get("roles") as MutableCollection<String>)
                .map { it -> GrantedAuthority { "ROLE_$it" } }
                .toCollection(mutableSetOf())

        val strings: Collection<String> = (claims["resource_access"] as? Map<*, *>)
            ?.values?.flatMap { (it as Map<*, *>).values }
            ?.flatMap { it as Collection<String> } as Collection<String>

        roles.addAll(strings.map { GrantedAuthority { "ROLE_$it" } }
            .toCollection(mutableSetOf()))

        return roles

    }

}
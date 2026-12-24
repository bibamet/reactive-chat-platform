package ru.itpark.oauth2loginkeycloak.infrastructure.repo

import org.springframework.data.repository.reactive.ReactiveCrudRepository
import org.springframework.stereotype.Repository
import reactor.core.publisher.Mono
import ru.itpark.oauth2loginkeycloak.domain.appuser.AppUser

@Repository
interface AppUserRepo : ReactiveCrudRepository<AppUser, Long> {
    fun findByProviderAndProviderUserId(provider: String, providerUserId: String): Mono<AppUser>
}
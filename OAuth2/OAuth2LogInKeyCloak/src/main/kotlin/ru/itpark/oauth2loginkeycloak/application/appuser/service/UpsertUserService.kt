package ru.itpark.oauth2loginkeycloak.application.appuser.service

import org.springframework.stereotype.Service
import reactor.core.publisher.Mono
import reactor.kotlin.core.publisher.switchIfEmpty
import ru.itpark.oauth2loginkeycloak.domain.appuser.AppUser
import ru.itpark.oauth2loginkeycloak.infrastructure.repo.AppUserRepo
import java.time.OffsetDateTime

@Service
class UpsertUserService(
    private val appUserRepo: AppUserRepo
) {

    fun upsertUser(
        clientId: String,
        sub: String,
        name: String?,
        picture: String?,
        email: String?,
    ): Mono<AppUser> {

        val now = OffsetDateTime.now()

        return appUserRepo.findByProviderAndProviderUserId(clientId, sub)
            .flatMap { existing ->
                val updated = existing.copy(
                    email = email ?: existing.email,
                    name = name ?: existing.name,
                    pictureUrl = picture ?: existing.pictureUrl,
                    updatedAt = now,
                )
                appUserRepo.save(updated)
            }.switchIfEmpty {

                val newUser = AppUser(
                    provider = clientId,
                    providerUserId = sub,
                    email = email,
                    name = name,
                    pictureUrl = picture,
                    createdAt = now,
                    updatedAt = now,
                )

                appUserRepo.save(newUser)

            }

    }

}
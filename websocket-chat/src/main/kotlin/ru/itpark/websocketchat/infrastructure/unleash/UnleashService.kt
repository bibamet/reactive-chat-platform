package ru.itpark.websocketchat.infrastructure.unleash

import io.getunleash.Unleash
import org.springframework.stereotype.Service

@Service
class UnleashService(
    private val unleash: Unleash,
) {

    fun isChatFileUploadEnabled(): Boolean {
        return unleash.isEnabled(FEATURES.CHAT_FILE_UPLOAD)
    }

}
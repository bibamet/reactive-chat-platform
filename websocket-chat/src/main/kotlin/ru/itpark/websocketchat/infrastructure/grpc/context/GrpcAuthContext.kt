package ru.itpark.websocketchat.infrastructure.grpc.context

import io.grpc.Context
import org.springframework.stereotype.Service

@Service
class GrpcAuthContext {
    val AUTH_CONTEXT_KEY: Context.Key<String> = Context.key("token")
    val SUBJECT_CONTEXT_KEY: Context.Key<String> = Context.key("subject")
    val AUTHORITIES_CONTEXT_KEY: Context.Key<String> = Context.key("authorities")
}
package ru.itpark.websocketchat.infrastructure.grpc.interceptors

import io.grpc.*
import net.devh.boot.grpc.server.interceptor.GrpcGlobalServerInterceptor
import org.slf4j.LoggerFactory
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.oauth2.jwt.JwtException
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import ru.itpark.websocketchat.application.user.service.UserService
import ru.itpark.websocketchat.infrastructure.grpc.context.GrpcAuthContext
import ru.itpark.websocketchat.infrastructure.security.JwtUtils

@GrpcGlobalServerInterceptor
class CustomServerInterceptor(
    private val jwtUtils: JwtUtils,
    private val userService: UserService,
    private val authContext: GrpcAuthContext,
    private val decoder: NimbusJwtDecoder,
) : ServerInterceptor {

    companion object {

        private val AUTHORIZATION_KEY =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER)
        private val CORRELATION_ID_KEY =
            Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER)

    }

    private val logger = LoggerFactory.getLogger(CustomServerInterceptor::class.java)

    override fun <ReqT : Any?, RespT : Any?> interceptCall(
        call: ServerCall<ReqT?, RespT?>?,
        headers: Metadata?,
        next: ServerCallHandler<ReqT?, RespT?>?,
    ): ServerCall.Listener<ReqT?> {

        var token = headers?.get(AUTHORIZATION_KEY)
        val correlation_id = headers?.get(CORRELATION_ID_KEY)

        logger.info(
            "Incoming gRPC call: method={}, correlation_id={}, auth_token_presented={}",
            call?.methodDescriptor?.fullMethodName ?: "UNKNOWN METHOD",
            correlation_id,
            token != null
        )

        if (token.isNullOrBlank() || !token.startsWith("Bearer ")) {
            call?.close(
                Status.UNAUTHENTICATED.withDescription("Missing or invalid auth token"),
                Metadata()
            )
            return object : ServerCall.Listener<ReqT?>() {}
        }

        token = token.removePrefix("Bearer ")

        val jwtToken = try {
            decoder.decode(token)
        } catch (e: JwtException) {
            call?.close(
                Status.UNAUTHENTICATED.withDescription("Invalid token"),
                Metadata()
            )
            return object : ServerCall.Listener<ReqT?>() {}
        }

        return try {

            val claims = jwtToken.claims

            val username = jwtToken.subject
            val roles =
                ((claims["realm_access"] as? Map<*, *>)?.get("roles") as MutableCollection<String>)
                    .map { GrantedAuthority { "ROLE_$it" } }
                    .toCollection(mutableSetOf())

            val strings: Collection<String> = (claims["resource_access"] as? Map<*, *>)
                ?.values?.flatMap { (it as Map<*, *>).values }
                ?.flatMap { it as Collection<String> } as Collection<String>

            roles.addAll(strings.map { GrantedAuthority { "ROLE_$it" } }
                .toCollection(mutableSetOf()))

            val ctx = Context.current().withValues(
                authContext.AUTH_CONTEXT_KEY, token,
                authContext.SUBJECT_CONTEXT_KEY, username,
                authContext.AUTHORITIES_CONTEXT_KEY, roles.joinToString(",") { it.authority }
            )

//        next?.startCall(call, headers)
            Contexts.interceptCall<ReqT, RespT>(ctx, call, headers, next)
        } catch (e: Exception) {
            logger.error(e.message, e)
            call?.close(
                Status.UNAUTHENTICATED.withDescription("Authentication failed"),
                Metadata()
            )
            object : ServerCall.Listener<ReqT?>() {}
        }
    }
}
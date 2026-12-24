package ru.itpark.oauth2loginkeycloak.infrastructure.grpc.interceptors

import io.grpc.*
import net.devh.boot.grpc.client.interceptor.GrpcGlobalClientInterceptor
import org.slf4j.LoggerFactory
import java.util.UUID

@GrpcGlobalClientInterceptor
class CustomInterceptor : ClientInterceptor {

    companion object {
        private val CORRELATION_ID: Metadata.Key<String> =
            Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER)
    }

    private val logger = LoggerFactory.getLogger(CustomInterceptor::class.java)

    override fun <ReqT : Any?, RespT : Any?> interceptCall(
        method: MethodDescriptor<ReqT?, RespT?>?,
        callOptions: CallOptions?,
        next: Channel?,
    ): ClientCall<ReqT?, RespT?>? {

        return object : ForwardingClientCall.SimpleForwardingClientCall<ReqT, RespT>(
            next?.newCall<ReqT, RespT>(method, callOptions)
        ) {

            override fun start(responseListener: Listener<RespT?>?, headers: Metadata?) {

                val correlationId = UUID.randomUUID().toString()
                headers?.put(CORRELATION_ID, correlationId)

                logger.info("Outgoing gRPC call: method={}, correlationId={}",
                    method,
                    correlationId)

                super.start(responseListener, headers)

            }
        }

    }
}
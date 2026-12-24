package ru.itpark.websocketchat.infrastructure.grpc.extensions

import java.time.Instant

class AdditionalFunctions {
    companion object {
        fun Instant.toProtoTimestamp(): com.google.protobuf.Timestamp {
            return com.google.protobuf.Timestamp.newBuilder()
                .setNanos(this.nano)
                .build()
        }
    }

}
package ru.itpark.websocketchat.infrastructure.websocket.sink.exceptions

class TooBigFrameException(val size: Int) : RuntimeException("Too big frame: $size KB")
package ru.itpark.websocketchat.presentation

import org.springframework.web.bind.annotation.CrossOrigin
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import reactor.core.publisher.Mono

@RestController
@RequestMapping("/test")
@CrossOrigin(origins = ["*"])
class TestController {

    @GetMapping
    fun test(): Mono<String> = Mono.just("OK")

}
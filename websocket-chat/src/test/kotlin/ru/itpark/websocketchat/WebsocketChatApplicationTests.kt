//package ru.itpark.websocketchat
//
//import org.junit.jupiter.api.Test
//import org.springframework.boot.test.context.SpringBootTest
//import org.springframework.boot.test.context.TestConfiguration
//import org.springframework.context.annotation.Bean
//import org.springframework.security.authentication.ReactiveAuthenticationManager
//import org.springframework.security.config.annotation.method.configuration.EnableReactiveMethodSecurity
//import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity
//import org.springframework.security.config.web.server.SecurityWebFiltersOrder
//import org.springframework.security.config.web.server.ServerHttpSecurity
//import org.springframework.security.web.server.SecurityWebFilterChain
//import org.springframework.security.web.server.authentication.AuthenticationWebFilter
//import org.springframework.security.web.server.authentication.ServerAuthenticationConverter
//
//@SpringBootTest
//class WebsocketChatApplicationTests {
//
//    @Test
//    fun contextLoads() {
//    }
//
//    @TestConfiguration
//    @EnableWebFluxSecurity
//    @EnableReactiveMethodSecurity
//    class SecurityConfig(
//        private val jwtConverter: ServerAuthenticationConverter,
//        private val jwtManager: ReactiveAuthenticationManager
//    ) {
//        @Bean
//        fun securityFilterChain(http: ServerHttpSecurity): SecurityWebFilterChain {
//
//            val webFilter = AuthenticationWebFilter(jwtManager).apply {
//                setServerAuthenticationConverter(jwtConverter)
//            }
//
//            return http
//                .authorizeExchange { exchanges ->
//                    exchanges.pathMatchers("/test/**").authenticated()
//                    exchanges.anyExchange().permitAll()
//                }
//                .addFilterAt(webFilter, SecurityWebFiltersOrder.AUTHENTICATION)
//                .csrf { it.disable() }
//                .build()
//        }
//    }
//
//}

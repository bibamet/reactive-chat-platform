package ru.itpark.websocketchat.infrastructure.s3.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import java.net.URI

@Configuration
class S3ConfigurationInfo(

    @Value("\${app.s3.url}")
    private val s3url: String,

    @Value("\${app.s3.presigner-url}")
    private val presignerUrl: String,

    @Value("\${app.s3.access-key}")
    private val accessKey: String,

    @Value("\${app.s3.secret-key}")
    private val secretKey: String

) {

    @Bean
    fun s3CredentialsProvider(): AwsCredentialsProvider {
        require(accessKey.isNotBlank()) {
            "S3 access key must not be blank"
        }

        require(secretKey.isNotBlank()) {
            "S3 secret key must not be blank"
        }

        return StaticCredentialsProvider.create(
            AwsBasicCredentials.create(
                accessKey,
                secretKey
            )
        )
    }

    @Bean(destroyMethod = "close")
    fun s3Client(
        s3CredentialsProvider: AwsCredentialsProvider
    ): S3Client =
        S3Client.builder()
            .region(Region.US_EAST_1)
            .endpointOverride(URI.create(s3url))
            .credentialsProvider(s3CredentialsProvider)
            .forcePathStyle(true)
            .build()

    @Bean(destroyMethod = "close")
    fun s3Presigner(
        s3CredentialsProvider: AwsCredentialsProvider
    ): S3Presigner =
        S3Presigner.builder()
            .region(Region.US_EAST_1)
            .endpointOverride(URI.create(presignerUrl))
            .credentialsProvider(s3CredentialsProvider)
            .serviceConfiguration(
                S3Configuration.builder()
                    .pathStyleAccessEnabled(true)
                    .build()
            )
            .build()
}
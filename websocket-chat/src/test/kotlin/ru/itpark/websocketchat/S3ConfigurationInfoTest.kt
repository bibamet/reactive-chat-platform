package ru.itpark.websocketchat.infrastructure.s3.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.presigner.S3Presigner

class S3ConfigurationInfoTest {

    private val contextRunner = ApplicationContextRunner()
        .withUserConfiguration(S3ConfigurationInfo::class.java)
        .withPropertyValues(
            "app.s3.url=http://storage-s3:9000",
            "app.s3.presigner-url=http://localhost:9000",
            "app.s3.access-key=test-access-key",
            "app.s3.secret-key=test-secret-key"
        )

    @Test
    fun `should create S3 beans with configured credentials`() {
        contextRunner.run { context ->

            assertThat(context).hasNotFailed()

            assertThat(context)
                .hasSingleBean(AwsCredentialsProvider::class.java)
                .hasSingleBean(S3Client::class.java)
                .hasSingleBean(S3Presigner::class.java)

            val provider = context.getBean(
                AwsCredentialsProvider::class.java
            )

            val credentials = provider.resolveCredentials()

            assertThat(credentials.accessKeyId())
                .isEqualTo("test-access-key")

            assertThat(credentials.secretAccessKey())
                .isEqualTo("test-secret-key")
        }
    }

    @Test
    fun `should fail when access key is blank`() {
        contextRunner
            .withPropertyValues("app.s3.access-key=")
            .run { context ->
                assertThat(context).hasFailed()

                assertThat(context.startupFailure)
                    .hasRootCauseInstanceOf(
                        IllegalArgumentException::class.java
                    )
                    .hasRootCauseMessage(
                        "S3 access key must not be blank"
                    )
            }
    }

    @Test
    fun `should fail when secret key is blank`() {
        contextRunner
            .withPropertyValues("app.s3.secret-key=")
            .run { context ->
                assertThat(context).hasFailed()

                assertThat(context.startupFailure)
                    .hasRootCauseInstanceOf(
                        IllegalArgumentException::class.java
                    )
                    .hasRootCauseMessage(
                        "S3 secret key must not be blank"
                    )
            }
    }
}
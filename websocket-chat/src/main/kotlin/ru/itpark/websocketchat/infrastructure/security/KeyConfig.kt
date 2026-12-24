package ru.itpark.websocketchat.infrastructure.security

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.FileAttribute
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

@Configuration(proxyBeanMethods = false)
class KeyConfig(
    @Value("\${APP_JWT_KEY_DIRECTORY:\${app.jwt.key-directory:.local-jwt}}")
    private val keyDirectory: String
) {

    private val logger = LoggerFactory.getLogger(KeyConfig::class.java)

    private val posixSupported =
        FileSystems.getDefault()
            .supportedFileAttributeViews()
            .contains("posix")

    @Bean
    fun jwtKeyPair(): KeyPair {

        val directory = Path.of(keyDirectory)
            .toAbsolutePath()
            .normalize()

        Files.createDirectories(
            directory,
            *permissions("rwx------")
        )

        val lockPath = directory.resolve(".keygen.lock")

        return FileChannel.open(
            lockPath,
            StandardOpenOption.CREATE,
            StandardOpenOption.WRITE
        ).use { channel ->

            channel.lock().use {
                loadOrGenerateKeyPair(directory)
            }
        }
    }

    private fun loadOrGenerateKeyPair(directory: Path): KeyPair {

        val privatePath = directory.resolve("private_key.pem")
        val publicPath = directory.resolve("public_key.pem")

        val privateExists = Files.exists(privatePath, NOFOLLOW_LINKS)
        val publicExists = Files.exists(publicPath, NOFOLLOW_LINKS)

        check(privateExists || !publicExists) {
            "JWT private key is missing. Restore it before startup."
        }

        val factory = KeyFactory.getInstance("RSA")

        val privateKey = if (privateExists) {

            check(Files.isRegularFile(privatePath, NOFOLLOW_LINKS)) {
                "Invalid JWT private key file"
            }

            if (posixSupported) {
                Files.setPosixFilePermissions(
                    privatePath,
                    PosixFilePermissions.fromString("rw-------")
                )
            }

            factory.generatePrivate(
                PKCS8EncodedKeySpec(
                    readPem(privatePath, "PRIVATE KEY")
                )
            )

        } else {

            val generator = KeyPairGenerator.getInstance("RSA")
            generator.initialize(2048)

            val generated = generator.generateKeyPair()

            writePem(
                privatePath,
                "PRIVATE KEY",
                generated.private.encoded
            )

            logger.info("Generated new JWT RSA private key")

            generated.private
        }

        val rsaPrivate = privateKey as? RSAPrivateCrtKey
            ?: error("Unsupported RSA private key format")

        check(rsaPrivate.modulus.bitLength() >= 2048) {
            "RSA key must be at least 2048 bits"
        }

        val derivedPublicKey = factory.generatePublic(
            RSAPublicKeySpec(
                rsaPrivate.modulus,
                rsaPrivate.publicExponent
            )
        ) as RSAPublicKey

        val publicKey = if (publicExists) {

            check(Files.isRegularFile(publicPath, NOFOLLOW_LINKS)) {
                "Invalid JWT public key file"
            }

            factory.generatePublic(
                X509EncodedKeySpec(
                    readPem(publicPath, "PUBLIC KEY")
                )
            ) as RSAPublicKey

        } else {

            writePem(
                publicPath,
                "PUBLIC KEY",
                derivedPublicKey.encoded
            )

            logger.info("Created JWT RSA public key")

            derivedPublicKey
        }

        check(
            publicKey.modulus == derivedPublicKey.modulus &&
            publicKey.publicExponent == derivedPublicKey.publicExponent
        ) {
            "JWT RSA public and private keys do not match"
        }

        logger.info("JWT RSA key pair ready")

        return KeyPair(publicKey, privateKey)
    }

    @Bean
    fun publicKey(jwtKeyPair: KeyPair): PublicKey =
        jwtKeyPair.public

    @Bean
    fun privateKey(jwtKeyPair: KeyPair): PrivateKey =
        jwtKeyPair.private

    @Bean
    fun bCryptPasswordEncoder(): BCryptPasswordEncoder =
        BCryptPasswordEncoder()

    private fun readPem(path: Path, type: String): ByteArray {

        val content = Files.readString(path)

        return Base64.getDecoder().decode(
            content
                .replace("-----BEGIN $type-----", "")
                .replace("-----END $type-----", "")
                .replace("\\s".toRegex(), "")
        )
    }

    private fun writePem(
        path: Path,
        type: String,
        encoded: ByteArray
    ) {

        val base64 = Base64.getMimeEncoder(
            64,
            byteArrayOf(10)
        ).encodeToString(encoded)

        val pem = "-----BEGIN $type-----\n$base64\n-----END $type-----\n"

        val temporaryFile = Files.createTempFile(
            path.parent,
            ".jwt-key-",
            ".tmp",
            *permissions("rw-------")
        )

        try {

            Files.writeString(
                temporaryFile,
                pem,
                StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING
            )

            try {

                Files.move(
                    temporaryFile,
                    path,
                    StandardCopyOption.ATOMIC_MOVE
                )

            } catch (exception: AtomicMoveNotSupportedException) {

                Files.move(temporaryFile, path)
            }

        } finally {
            Files.deleteIfExists(temporaryFile)
        }
    }

    private fun permissions(
        mode: String
    ): Array<FileAttribute<*>> =
        if (posixSupported) {
            arrayOf(
                PosixFilePermissions.asFileAttribute(
                    PosixFilePermissions.fromString(mode)
                )
            )
        } else {
            emptyArray()
        }
}

package com.klmin.eodiya.chat.adapter.out.s3

import com.klmin.eodiya.chat.application.port.out.PhotoStorePort
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3ClientBuilder
import java.net.URI
import java.time.Duration

/** endpoint 는 로컬의 S3 흉내를 쓸 때만 넣는다. */
@ConfigurationProperties("eodiya.photo")
internal data class PhotoProperties(val bucket: String, val endpoint: String)

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PhotoProperties::class)
internal class PhotoStoreConfig {

    @Bean
    fun photoStorePort(properties: PhotoProperties): PhotoStorePort = with(properties) { if (bucket.isBlank()) NoPhotoStore else S3PhotoStoreAdapter(s3Client(endpoint), bucket) }

    // 자격 증명과 리전은 AWS 기본 순서로 찾는다. EC2 에서는 인스턴스의 IAM 역할을 쓰므로 키를 넣지 않는다
    private fun s3Client(endpoint: String): S3Client = S3Client.builder()
        .httpClientBuilder(UrlConnectionHttpClient.builder())
        .overrideConfiguration { it.apiCallTimeout(TIMEOUT) }
        .apply { if (endpoint.isNotBlank()) useLocal(endpoint) }
        .build()

    private fun S3ClientBuilder.useLocal(endpoint: String) = endpointOverride(URI(endpoint))
        .forcePathStyle(true)
        .region(Region.AP_NORTHEAST_2)
        .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local")))

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(10)
    }
}

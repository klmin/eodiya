package com.klmin.eodiya.testing

import org.assertj.core.api.Assertions.assertThat
import org.springframework.web.client.RestClient
import org.springframework.web.client.body
import tools.jackson.databind.SerializationFeature
import tools.jackson.databind.json.JsonMapper
import java.nio.file.Files
import java.nio.file.Path

/**
 * openapi/<서비스>.json 은 프론트 타입 생성에 쓰는 API 계약 파일이다.
 * API를 바꾸면 ./gradlew updateOpenApi 로 갱신하고 같이 커밋한다.
 */
object OpenApiSpec {
    private val SPEC = Path.of(System.getProperty("openapi.spec"))
    private val MAPPER = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build()

    fun verify(port: Int) {
        // body<String>(): 코틀린 확장 함수. 자바의 body(String.class) 자리
        val body = RestClient.create("http://localhost:$port").get().uri("/v3/api-docs").retrieve().body<String>()
        val actual = MAPPER.readTree(body)

        if (java.lang.Boolean.getBoolean("openapi.update")) {
            Files.writeString(SPEC, MAPPER.writeValueAsString(actual) + "\n")
            return
        }

        // as 는 코틀린 예약어라 AssertJ 의 as() 는 백틱으로 부른다
        assertThat(SPEC).`as`("%s 가 없습니다. ./gradlew updateOpenApi 를 실행하세요.", SPEC).exists()
        assertThat(actual)
            .`as`("API가 %s 와 다릅니다. ./gradlew updateOpenApi 로 갱신하고 프론트에서 npm run api:types 를 실행하세요.", SPEC.fileName)
            .isEqualTo(MAPPER.readTree(Files.readString(SPEC)))
    }
}

// 서비스마다 폴더가 하나다(core, ...). 공통 규칙은 buildSrc 의 eodiya.service 에 있다
plugins {
    id("com.diffplug.spotless")
}

repositories {
    mavenCentral()
}

// 서비스에 속하지 않는 빌드 스크립트의 포맷
spotless {
    kotlinGradle {
        target("*.gradle.kts", "buildSrc/*.gradle.kts", "buildSrc/src/**/*.gradle.kts")
        ktlint("1.8.0").setEditorConfigPath(file("../.editorconfig"))
    }
}

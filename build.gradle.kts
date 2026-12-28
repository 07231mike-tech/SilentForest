plugins {
    java
}

group = "com.example"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://papermc.io")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.175-stable")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

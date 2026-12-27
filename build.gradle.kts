plugins {
    application
}

group = "brineholt"
version = "1.0"

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile> { options.encoding = "UTF-8" }

application {
    mainClass = "brineholt.Main"
}

tasks.jar {
    manifest { attributes("Main-Class" to "brineholt.Main") }
}

tasks.test {
    useJUnitPlatform()
    systemProperty("java.awt.headless", "true")
}

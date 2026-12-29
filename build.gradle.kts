import net.ltgt.gradle.errorprone.errorprone

plugins {
    `java-library`
    `maven-publish`
    alias(libs.plugins.spotless)
    alias(libs.plugins.openjavaformat)
    alias(libs.plugins.errorprone)
}

description = "Result and Either for Java 21+"

repositories {
    mavenCentral()
}

java {
    withSourcesJar()
    withJavadocJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 21
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    // JDK 21 needs this flag to read type-use annotations from class files.
    options.compilerArgs.add("-XDaddTypeAnnotationsToSymbol=true")
    options.errorprone {
        error("NullAway")
        option("NullAway:OnlyNullMarked", true)
        option("NullAway:JSpecifyMode", true)
    }
}

tasks.javadoc {
    options.encoding = "UTF-8"
    (options as StandardJavadocDocletOptions).apply {
        addBooleanOption("Xdoclint:all,-missing", true)
        addBooleanOption("Werror", true)
    }
}

dependencies {
    errorprone(libs.errorprone.core)
    errorprone(libs.nullaway)

    compileOnly(libs.jspecify)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

publishing {
    publications {
        create<MavenPublication>("library") {
            from(components["java"])
            pom {
                name = project.name
                description = project.description
                url = "https://github.com/gate-guardian/okor"
                licenses {
                    license {
                        name = "Apache License, Version 2.0"
                        url = "https://www.apache.org/licenses/LICENSE-2.0"
                    }
                }
                developers {
                    developer {
                        id = "gate-guardian"
                        name = "Gate Guardian"
                        url = "https://github.com/gate-guardian"
                    }
                }
                scm {
                    connection = "scm:git:https://github.com/gate-guardian/okor.git"
                    developerConnection = "scm:git:ssh://git@github.com/gate-guardian/okor.git"
                    url = "https://github.com/gate-guardian/okor"
                }
                issueManagement {
                    system = "GitHub Issues"
                    url = "https://github.com/gate-guardian/okor/issues"
                }
            }
        }
    }
    repositories {
        maven {
            name = "MorphismMC"
            url = uri("https://repo.morphismmc.net/releases")
            credentials {
                username = providers.environmentVariable("MORPHISMMC_MAVEN_USERNAME")
                    .orElse(providers.gradleProperty("morphismmcMavenUsername"))
                    .orNull
                password = providers.environmentVariable("MORPHISMMC_MAVEN_PASSWORD")
                    .orElse(providers.gradleProperty("morphismmcMavenPassword"))
                    .orNull
            }
        }
    }
}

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
    toolchain.languageVersion = JavaLanguageVersion.of(21)
    withSourcesJar()
    withJavadocJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    // The -XD flag lets NullAway read type-use annotations from class files on JDK 21.
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror", "-XDaddTypeAnnotationsToSymbol=true"))
    options.errorprone {
        error("NullAway")
        option("NullAway:OnlyNullMarked")
        option("NullAway:JSpecifyMode")
    }
}

tasks.javadoc {
    with(options as StandardJavadocDocletOptions) {
        encoding = "UTF-8"
        addBooleanOption("Xdoclint:all,-missing", true)
        addBooleanOption("Werror", true)
    }
}

dependencies {
    errorprone(libs.errorprone.core)
    errorprone(libs.nullaway)

    compileOnly(libs.jspecify)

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
                val repository = "gate-guardian/okor"
                val repositoryUrl = "https://github.com/$repository"

                name = project.name
                description = project.description
                url = repositoryUrl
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
                    connection = "scm:git:$repositoryUrl.git"
                    developerConnection = "scm:git:ssh://git@github.com/$repository.git"
                    url = repositoryUrl
                }
                issueManagement {
                    system = "GitHub Issues"
                    url = "$repositoryUrl/issues"
                }
            }
        }
    }
    repositories {
        maven {
            name = "MorphismMC"
            url = uri("https://repo.morphismmc.net/releases")
            credentials {
                username = providers.environmentVariable("MORPHISMMC_MAVEN_USERNAME").orNull
                password = providers.environmentVariable("MORPHISMMC_MAVEN_PASSWORD").orNull
            }
        }
    }
}

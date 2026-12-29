import net.ltgt.gradle.errorprone.errorprone

plugins {
    `java-library`
    `maven-publish`
    id("com.diffplug.spotless") version "8.12.0"
    id("dev.openjavaformat.java-format") version "21.2.0"
    id("net.ltgt.errorprone") version "5.2.0"
}

description = "Result and Either for Java 21+ with no third-party runtime dependencies"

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
    errorprone("com.google.errorprone:error_prone_core:2.54.0")
    errorprone("com.uber.nullaway:nullaway:0.14.4")

    compileOnly("org.jspecify:jspecify:1.0.0")

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

val checkPomZeroDependencies = tasks.register("checkPomZeroDependencies") {
    group = "verification"
    description = "Verifies that the published Maven POM declares zero dependencies."
    val pomTask = tasks.named<GenerateMavenPom>("generatePomFileForLibraryPublication")
    dependsOn(pomTask)
    val pomFile = pomTask.map { it.destination }
    doLast {
        val content = pomFile.get().readText(Charsets.UTF_8)
        check(!content.contains("<dependencies>")) {
            "Published POM must not contain <dependencies>:\n$content"
        }
    }
}

tasks.check {
    dependsOn(checkPomZeroDependencies)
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

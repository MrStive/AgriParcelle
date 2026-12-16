import com.diffplug.spotless.extra.wtp.EclipseWtpFormatterStep
import net.ltgt.gradle.errorprone.CheckSeverity
import net.ltgt.gradle.errorprone.errorprone
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask
import org.springframework.boot.gradle.tasks.bundling.BootJar
import java.util.jar.JarFile

buildscript {
    dependencies {
        classpath("org.openapitools:openapi-generator-gradle-plugin:7.11.0")
    }
}

plugins {
    java
    jacoco
    id("application")
    id("org.springframework.boot") version "3.4.13"
    id("io.spring.dependency-management") version "1.1.7"
    id("org.openapi.generator") version "7.11.0"
    id("com.google.cloud.tools.jib") version "3.4.4"
    id("com.diffplug.spotless") version "7.0.4"
    id("net.ltgt.errorprone") version "3.1.0"
}

application {
    mainClass = "cm.domeni.agriparcelle.AgriParcelleApplication"
}

group = "cm.domeni.agriparcelle"
version = providers.gradleProperty("version").orElse("0.1.0-SNAPSHOT").get()

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenLocal()
    mavenCentral()
}

configurations {
    compileOnly {
        extendsFrom(configurations.annotationProcessor.get())
    }
}

val springCloudVersion = "2024.0.3"
val mapstructVersion = "1.6.3"
val lombokVersion = "1.18.42"
val errorProneVersion = "2.48.0"
val nullAwayVersion = "0.13.1"
val mockitoVersion = "5.22.0"
val byteBuddyVersion = "1.18.7"
val jtsVersion = "1.20.0"
val restAssuredVersion = "5.5.0"
val awsSdkVersion = "2.30.38"
val openPdfVersion = "2.0.3"
val commonsCsvVersion = "1.12.0"
// Must stay aligned with the swagger-core version pulled in by springdoc.
val swaggerAnnotationsVersion = "2.2.30"

dependencyManagement {
    imports {
        mavenBom("org.springframework.cloud:spring-cloud-dependencies:$springCloudVersion")
    }
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("io.micrometer:micrometer-registry-prometheus")
    implementation("net.logstash.logback:logstash-logback-encoder:8.0")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    // Argon2 password hashing (Argon2PasswordEncoder)
    implementation("org.bouncycastle:bcprov-jdk18on:1.80")

    // Geospatial persistence (PostGIS + JTS)
    implementation("org.hibernate.orm:hibernate-spatial")
    implementation("org.locationtech.jts:jts-core:$jtsVersion")

    // Database migrations
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("org.postgresql:postgresql")

    // Local object storage (MinIO / S3 compatible)
    implementation("software.amazon.awssdk:s3:$awsSdkVersion")
    implementation("software.amazon.awssdk:url-connection-client:$awsSdkVersion")

    // Exports (PDF + CSV)
    implementation("com.github.librepdf:openpdf:$openPdfVersion")
    implementation("org.apache.commons:commons-csv:$commonsCsvVersion")

    // API documentation
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.9")
    implementation("io.swagger.core.v3:swagger-annotations-jakarta:$swaggerAnnotationsVersion")

    // Mapping / boilerplate
    compileOnly("org.projectlombok:lombok:$lombokVersion")
    annotationProcessor("org.projectlombok:lombok:$lombokVersion")
    implementation("org.mapstruct:mapstruct:$mapstructVersion")
    annotationProcessor("org.mapstruct:mapstruct-processor:$mapstructVersion")
    annotationProcessor("org.projectlombok:lombok-mapstruct-binding:0.2.0")

    // Static analysis / null safety
    implementation("org.jspecify:jspecify:1.0.0")
    errorprone("com.google.errorprone:error_prone_core:$errorProneVersion")
    errorprone("com.uber.nullaway:nullaway:$nullAwayVersion")

    // Tests
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:postgresql")
    testImplementation("io.rest-assured:rest-assured:$restAssuredVersion")
    testImplementation("io.rest-assured:spring-mock-mvc:$restAssuredVersion")
    testImplementation("org.mockito:mockito-core:$mockitoVersion")
    testImplementation("org.mockito:mockito-junit-jupiter:$mockitoVersion")
    testImplementation("net.bytebuddy:byte-buddy:$byteBuddyVersion")
    testRuntimeOnly("net.bytebuddy:byte-buddy-agent:$byteBuddyVersion")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testCompileOnly("org.projectlombok:lombok:$lombokVersion")
    testAnnotationProcessor("org.projectlombok:lombok:$lombokVersion")
    testAnnotationProcessor("org.mapstruct:mapstruct-processor:$mapstructVersion")
}

tasks.withType<Test> {
    useJUnitPlatform()
    jvmArgs("-XX:+EnableDynamicAgentLoading")
    testLogging {
        showStandardStreams = true
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

jacoco {
    toolVersion = "0.8.14"
}

val jacocoDomainAndGisIncludes =
    listOf(
        "cm/domeni/agriparcelle/domain/**",
        "cm/domeni/agriparcelle/service/ParcelService*.class",
        "cm/domeni/agriparcelle/service/mapper/ParcelMapper*.class",
        "cm/domeni/agriparcelle/repositories/impl/ParcelRepositoryImpl*.class",
        "cm/domeni/agriparcelle/api/filter/IdempotencyFilter*.class",
    )

tasks.test {
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(false)
    }
    classDirectories.setFrom(
        files(
            classDirectories.files.map {
                fileTree(it) {
                    exclude("**/cm/domeni/generated/**")
                }
            },
        ),
    )
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    classDirectories.setFrom(
        files(
            classDirectories.files.map {
                fileTree(it) {
                    include(jacocoDomainAndGisIncludes)
                    exclude("**/cm/domeni/generated/**")
                }
            },
        ),
    )
    violationRules {
        rule {
            element = "BUNDLE"
            limit {
                counter = "INSTRUCTION"
                value = "COVEREDRATIO"
                minimum = "0.80".toBigDecimal()
            }
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

tasks.register("verifyBootJarStartClass") {
    group = "verification"
    description = "Verifies bootJar has a valid Start-Class manifest entry."
    dependsOn(tasks.named("bootJar"))
    doLast {
        val bootJar =
            tasks
                .named<BootJar>("bootJar")
                .get()
                .archiveFile
                .get()
                .asFile
        JarFile(bootJar).use { jar ->
            val startClass = jar.manifest.mainAttributes.getValue("Start-Class")
            check(!startClass.isNullOrBlank()) {
                "Start-Class is missing in ${bootJar.name}"
            }
            check(!startClass.contains("/")) {
                "Start-Class must be a fully-qualified class name, got: $startClass"
            }
            check(!startClass.endsWith(".java")) {
                "Start-Class must not be a source file path, got: $startClass"
            }
        }
    }
}

tasks.named("check") {
    dependsOn("verifyBootJarStartClass")
    dependsOn(tasks.jacocoTestReport)
    dependsOn(tasks.jacocoTestCoverageVerification)
}

val errorproneClasspath by configurations.creating {
    isCanBeResolved = true
    isCanBeConsumed = false
    extendsFrom(configurations.errorprone.get())
}

tasks.withType<JavaCompile> {
    doFirst {
        val jarsToMoveToClasspathNames =
            listOf(
                "error_prone_core",
                "error_prone_annotations",
                "error_prone_check_api",
                "nullaway",
                "jsr305",
                "aopalliance",
                "dataflow",
            )
        val jarsForClasspath =
            errorproneClasspath.files.filter { jarFile ->
                jarsToMoveToClasspathNames.any { jarName -> jarFile.name.startsWith(jarName) }
            }
        val originalModulePath = configurations.compileClasspath.get().files
        val filteredModulePath = originalModulePath.minus(jarsForClasspath.toSet())
        val newClasspath = classpath.plus(jarsForClasspath)
        options.compilerArgs.addAll(
            listOf(
                "--module-path",
                filteredModulePath.joinToString(separator = File.pathSeparator) { it.absolutePath },
            ),
        )
        classpath = files(newClasspath)
    }
    options.compilerArgs.addAll(listOf("--should-stop=ifError=FLOW"))
    options.errorprone {
        disableWarningsInGeneratedCode = true
        excludedPaths.set(".*/build/generated/sources/.*")
        disableAllChecks.set(true)
        check("NullAway", CheckSeverity.ERROR)
        option("NullAway:AnnotatedPackages", "cm.domeni.agriparcelle")
        option("NullAway:JSpecifyMode", true)
        option("NullAway:TreatGeneratedAsUnannotated", true)
        option("NullAway:CheckOptionalEmptiness", true)
        option("NullAway:SuggestSuppressions", true)
        option(
            "NullAway:ExcludedClasses",
            listOf(
                "cm.domeni.agriparcelle.AgriParcelleApplication",
                "cm.domeni.agriparcelle.config",
            ).joinToString(","),
        )
        option(
            "NullAway:ExcludedClassAnnotations",
            listOf(
                "org.mapstruct.Mapper",
                "org.springframework.boot.test.context.SpringBootTest",
                "org.junit.jupiter.api.Test",
                "org.junit.jupiter.api.extension.ExtendWith",
                "org.junit.jupiter.api.BeforeEach",
                "org.mockito.Mock",
                "org.springframework.context.annotation.Configuration",
                "org.springframework.boot.autoconfigure.SpringBootApplication",
                "jakarta.annotation.Generated",
                "com.fasterxml.jackson.annotation.JsonProperty",
                "jakarta.persistence.Converter",
                "jakarta.persistence.Entity",
                "jakarta.persistence.Embeddable",
            ).joinToString(","),
        )
        option(
            "NullAway:CustomNullableAnnotations",
            listOf(
                "org.springframework.lang.Nullable",
                "jakarta.annotation.Nullable",
                "org.jspecify.annotations.Nullable",
            ).joinToString(","),
        )
        option(
            "NullAway:CustomNonnullAnnotations",
            listOf(
                "org.springframework.lang.NonNull",
                "jakarta.annotation.Nonnull",
                "org.jspecify.annotations.NonNull",
            ).joinToString(","),
        )
        option("NullAway:HandleTestAssertionLibraries", true)
        option(
            "NullAway:ExcludedFieldAnnotations",
            listOf(
                "org.springframework.beans.factory.annotation.Autowired",
                "jakarta.inject.Inject",
                "lombok.Generated",
                "lombok.NonNull",
                "org.jspecify.annotations.NonNull",
            ).joinToString(","),
        )
    }
}

tasks.named<JavaCompile>("compileTestJava") {
    options.errorprone.isEnabled.set(false)
}

tasks.register<GenerateTask>("mainOpenApiGenerate") {
    generatorName = "spring"
    templateDir.set("$rootDir/openapi/templates/spring-boot")
    inputSpec = "$rootDir/openapi/main.yaml"
    outputDir =
        layout.buildDirectory
            .dir("generated/sources/openapi")
            .get()
            .asFile.path
    apiPackage = "cm.domeni.generated.agriparcelle.api"
    modelPackage = "cm.domeni.generated.agriparcelle.dto"
    configOptions =
        mapOf(
            "dateLibrary" to "java8-localdatetime",
            "library" to "spring-boot",
            "interfaceOnly" to "true",
            "useTags" to "true",
            "skipDefaultInterface" to "true",
            "useSpringBoot3" to "true",
            "openApiNullable" to "false",
            "useBeanValidation" to "true",
        )
    typeMappings =
        mapOf(
            "time" to "java.time.LocalTime",
            "date" to "java.time.LocalDate",
            "date-time" to "java.time.LocalDateTime",
        )
    importMappings =
        mapOf(
            "LocalTime" to "java.time.LocalTime",
            "LocalDate" to "java.time.LocalDate",
            "LocalDateTime" to "java.time.LocalDateTime",
        )
    val generatedSourceCodeDir =
        file(outputDir.get() + "/src/main/java/cm/domeni/generated/agriparcelle")
    doFirst {
        generatedSourceCodeDir.deleteRecursively()
    }
    onlyIf {
        !generatedSourceCodeDir.exists() ||
            file(inputSpec.get()).lastModified() > generatedSourceCodeDir.lastModified()
    }
}

tasks.compileJava.get().dependsOn(tasks["mainOpenApiGenerate"])
sourceSets.main.get().java.srcDir(
    layout.buildDirectory
        .dir("generated/sources/openapi/src/main/java")
        .get()
        .asFile.path,
)

jib {
    val imageNamePrefix = System.getenv("DOCKER_IMAGE_PREFIX") ?: ""
    from {
        image = "eclipse-temurin:25-jre"
    }
    to {
        image =
            if (imageNamePrefix.isBlank()) {
                project.name
            } else {
                "$imageNamePrefix/${project.name}"
            }
        tags = setOf("${project.version}", "latest")
    }
    container {
        mainClass = "cm.domeni.agriparcelle.AgriParcelleApplication"
        creationTime = "USE_CURRENT_TIMESTAMP"
        ports = listOf("8080")
    }
}

spotless {
    java {
        targetExclude("build/**")
        toggleOffOn()
        googleJavaFormat("1.30.0")
            .reflowLongStrings()
            .formatJavadoc(true)
            .reorderImports(true)
            .groupArtifact("com.google.googlejavaformat:google-java-format")
    }
    kotlin {
        targetExclude("build/**")
        target("**/*.kts")
        ktlint("1.5.0")
    }
    format("xml", {
        targetExclude("build/**")
        target("src/**/*.xml")
        eclipseWtp(EclipseWtpFormatterStep.XML)
    })
    yaml {
        targetExclude("build/**")
        target("src/*/resources/**/*.yaml", "src/*/resources/**/*.yml", "openapi/**/*.yaml")
        jackson()
            .feature("ORDER_MAP_ENTRIES_BY_KEYS", true)
    }
}

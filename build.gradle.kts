/*
 * #%L
 * CICS Bundle Gradle Plugin
 * %%
 * Copyright (C) 2019 IBM Corp.
 * %%
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *  
 * SPDX-License-Identifier: EPL-2.0
 * #L%
 */
plugins {
    id("groovy")
    id("java-gradle-plugin")
    id("maven-publish")
    id("org.jreleaser") version "1.25.0"
    id("com.gradle.plugin-publish") version "2.1.1"
    id("signing")
    `kotlin-dsl`
}

group = "com.ibm.cics"
version = "1.0.15-SNAPSHOT"
val isReleaseVersion by extra(!version.toString().endsWith("SNAPSHOT"))

// Project metadata
val pluginDisplayName = "CICS Bundle Gradle Plugin"
val pluginDescription = "A Gradle plugin to build CICS bundles, including external dependencies, and deploy them into CICS TS."

gradlePlugin {
    website.set("https://github.com/IBM/cics-bundle-gradle")
    vcsUrl.set("https://github.com/IBM/cics-bundle-gradle")
    plugins {
        register("com.ibm.cics.bundle") {
            id = "com.ibm.cics.bundle"
            displayName = pluginDisplayName
            description = pluginDescription
            implementationClass = "com.ibm.cics.cbgp.BundlePlugin"
            tags.set(listOf("cics", "cicsts", "cicsbundle", "cics-bundle"))
        }
        register("com.ibm.cics.appdeploy") {
            id = "com.ibm.cics.appdeploy"
            displayName = "CICS AppDeploy Gradle Plugin"
            description = "A Gradle plugin to upload a WAR file directly to a Liberty JVM server in CICS TS that has the cicsts:appDeploy-1.0 feature, without building a CICS bundle."
            implementationClass = "com.ibm.cics.cbgp.AppDeployPlugin"
            tags.set(listOf("cics", "cicsts", "liberty", "appdeploy"))
        }
    }
}

signing {
    setRequired { !gradle.taskGraph.hasTask(":publishToMavenLocal") }
    val signingKeyId: String? by project
    val signingKey: String? by project
    val signingPassword: String? by project // pragma: allowlist secret
    useInMemoryPgpKeys(signingKeyId, signingKey, signingPassword)
    sign(publishing.publications)
}
fun MavenPom.licenseEpl20() {
    licenses {
        license {
            name.set("EPL-2.0")
            url.set("https://www.eclipse.org/legal/epl-2.0/")
        }
    }
}
fun MavenPom.ibmDeveloper() {
    developers {
        developer {
            name.set("IBM")
            email.set("noreply@ibm.com")
            organization.set("IBM")
            organizationUrl.set("https://www.ibm.com")
        }
    }
}
fun MavenPom.ibmScm() {
    scm {
        connection.set("scm:git:git://github.com/IBM/cics-bundle-gradle.git")
        developerConnection.set("scm:git:ssh://github.com:IBM/cics-bundle-gradle.git")
        url.set("http://github.com/IBM/cics-bundle-gradle/tree/main")
    }
}

publishing {
    repositories {
            maven {
            name = "local"
            url = layout.buildDirectory.dir("staging-deploy").get().asFile.toURI()
        }
    }
    publications {
        withType<MavenPublication>().configureEach {
            pom {
                name.set(pluginDisplayName)
                description.set(pluginDescription)
                url.set("https://github.com/IBM/cics-bundle-gradle")
                licenseEpl20()
                ibmDeveloper()
                ibmScm()
            }
        }
    }
}

jreleaser {
    project {
        name.set("cics-bundle-gradle")
        description.set(pluginDescription)
        authors.set(listOf("IBM"))
        license.set("EPL-2.0")
        links {
            homepage.set("https://github.com/IBM/cics-bundle-gradle")
        }
        inceptionYear.set("2019")
    }
    
    signing {
        active.set(org.jreleaser.model.Active.NEVER)
    }
    
    deploy {
        maven {
            mavenCentral {
                create("sonatype") {
                    active.set(org.jreleaser.model.Active.ALWAYS)
                    url.set("https://central.sonatype.com/api/v1/publisher")
                    stagingRepository("build/staging-deploy")
                    sign.set(false)
                    // Don't wait for Central to report the deployment as PUBLISHED, which can take hours.
                    skipPublicationCheck.set(true)
                }
            }
        }
    }
}

repositories {
    maven {
        name = "SonatypeSnapshots"
        url = uri("https://central.sonatype.com/repository/maven-snapshots")
    }
    mavenCentral()
}

defaultTasks("build")

dependencies {
    implementation("com.ibm.cics:cics-bundle-common:2.0.8")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.github.tomakehurst:wiremock-jre8:2.35.2")
    testImplementation(enforcedPlatform("org.spockframework:spock-bom:2.4-groovy-4.0"))
    testImplementation("org.spockframework:spock-junit4")
    testImplementation("org.spockframework:spock-core")
    
    // JUnit Platform (Jupiter) for Spock 2.x compatibility with Gradle 9
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine")
}

// The Kotlin Gradle plugin (via kotlin-dsl) pins Bouncy Castle 1.80 in this internal configuration, which is only
// used by its optional PGP helper tasks. Override it to a patched version. Remove once kotlin-dsl brings in KGP 2.4+.
configurations.matching { it.name == "kotlinBouncyCastleConfiguration" }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.bouncycastle") {
            useVersion("1.84")
            because("Avoid vulnerable Bouncy Castle 1.80 pinned by the Kotlin Gradle plugin")
        }
    }
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    
    // Configure test discovery for Spock tests
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = false
    }
}

tasks.register("setVersion") {
    group = "versioning"
    description = "Overwrites the version in build.gradle.kts. Pass -PnewVersion=<version>"
    doLast {
        val newVersion = project.property("newVersion") as String
        val buildFile = layout.projectDirectory.file("build.gradle.kts").asFile
        val updated = buildFile.readText().replaceFirst(
            Regex("""^version = ".*"$""", RegexOption.MULTILINE),
            """version = "$newVersion""""
        )
        buildFile.writeText(updated)
        logger.lifecycle("Version set to $newVersion")
    }
}

tasks.register("setReleaseVersion") {
    group = "versioning"
    description = "Sets the release version in build.gradle.kts, samples, and README. Pass -PnewVersion=<version>"
    dependsOn("setVersion")
    doLast {
        val newVersion = project.property("newVersion") as String
        val pluginVersionRegex = Regex("""(id 'com\.ibm\.cics\.(?:bundle|appdeploy)' version ')[^']+'""")
        listOf(
            "samples/gradle-war-sample/standalone-war-demo/build.gradle",
            "samples/gradle-multipart-sample/gradle-bundle-demo/build.gradle",
            "samples/gradle-osgi-sample/build.gradle",
            "samples/gradle-appdeploy-sample/build.gradle",
            "README.md"
        ).forEach { path ->
            val file = layout.projectDirectory.file(path).asFile
            file.writeText(file.readText().replace(pluginVersionRegex, "${'$'}1$newVersion'"))
        }
        logger.lifecycle("Release version set to $newVersion in samples and README")
    }
}

// Order of a release: build and test, stage locally, release to Maven Central and GitHub, then the Gradle Plugin Portal.
// Maven Central comes before the Portal because it is the step most likely to fail, and neither can be undone, so a
// failure there should leave nothing published.
// These are ordering rules only (not dependsOn), so each task can still be run on its own to retry just that step,
// e.g. `./gradlew publishPlugins` if only the Portal upload failed.
tasks.named("publish") { mustRunAfter("build") }
tasks.named("jreleaserFullRelease") { mustRunAfter("publish") }
tasks.named("publishPlugins") { mustRunAfter("jreleaserFullRelease") }

tasks.register("publishAll") {
    group = "publishing"
    description = "Publishes all artifacts to appropriate places depending on whether it's a snapshot or release build"

    // Never publish anything that hasn't passed the build and tests
    dependsOn("build")

    // Publish to local staging directory, always (using maven-publish)
    dependsOn("publish")

    if (isReleaseVersion) {
        // Publish to Maven Central and create the GitHub release, if a release (using org.jreleaser)
        dependsOn("jreleaserFullRelease")
        // Publish to Gradle Plugin Portal, if a release (using com.gradle.plugin-publish)
        dependsOn("publishPlugins")
    }
}


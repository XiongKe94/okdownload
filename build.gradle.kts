import com.vanniktech.maven.publish.AndroidSingleVariantLibrary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.MavenPublishBaseExtension
import com.vanniktech.maven.publish.SourcesJar

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    // AGP 9 has built-in Kotlin support; declaring KGP here only pins its version.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.androidx.room) apply false
    alias(libs.plugins.vanniktech.maven.publish) apply false
}

subprojects {
    group = property("GROUP") as String
    version = property("VERSION_NAME") as String

    // Shared publishing setup for every library module that applies the maven-publish plugin.
    // Coordinates / POM come from gradle.properties (GROUP, VERSION_NAME, POM_*) and each
    // module's own gradle.properties (POM_ARTIFACT_ID, POM_NAME, POM_DESCRIPTION).
    // See docs/publishing.md.
    plugins.withId("com.vanniktech.maven.publish") {
        extensions.configure<MavenPublishBaseExtension> {
            publishToMavenCentral(automaticRelease = false)

            // Release variant + sources. Maven Central accepts an empty javadoc jar, which avoids
            // AGP's Dokka-based javadoc task (it fails on recent JDKs).
            configure(
                AndroidSingleVariantLibrary(
                    javadocJar = JavadocJar.Empty(),
                    sourcesJar = SourcesJar.Sources(),
                    variant = "release",
                )
            )

            // Only sign when a key is configured (~/.gradle/gradle.properties or env), so
            // `publishToMavenLocal` and JitPack work without any secrets.
            if (providers.gradleProperty("signingInMemoryKey").isPresent ||
                providers.environmentVariable("ORG_GRADLE_PROJECT_signingInMemoryKey").isPresent
            ) {
                signAllPublications()
            }

            // JitPack builds with JITPACK=true and expects com.github.<user>.<repo> coordinates.
            if (System.getenv("JITPACK") == "true") {
                coordinates(
                    groupId = System.getenv("GROUP") ?: "com.github.XiongKe94",
                    artifactId = property("POM_ARTIFACT_ID") as String,
                    version = System.getenv("VERSION") ?: version.toString(),
                )
            }
        }
    }
}

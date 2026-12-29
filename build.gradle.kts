import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.3.10"
    id("org.jetbrains.intellij.platform") version "2.20.1"
    id("org.jetbrains.intellij.platform.grammarkit") version "2.20.1"
}

group = "io.github.asmflow"
version = "2026.1"

// Keep lexer and parser outputs separate. Both generators purge their target root before
// writing, so sharing one directory lets them delete each other's output when Gradle runs them
// in parallel or restores one from the build cache.
val generatedLexerDir = layout.buildDirectory.dir("generated/sources/armv7-lexer/java/main")
val generatedParserDir = layout.buildDirectory.dir("generated/sources/armv7-parser/java/main")

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        intellijIdea("2026.3.2")
        bundledModule("intellij.platform.debugger")
        testFramework(TestFrameworkType.Platform)
    }

    testImplementation("junit:junit:4.13.2")
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild.set("263")
        }

        changeNotes.set("Initial version")
    }
}

tasks {
    generateLexer {
        sourceFile.set(layout.projectDirectory.file("src/main/grammar/armv7/ARMv7.flex"))
        targetRootOutputDir.set(generatedLexerDir)
        purgeOldFiles.set(true)
    }

    generateParser {
        sourceFile.set(layout.projectDirectory.file("src/main/grammar/armv7/ARMv7.bnf"))
        targetRootOutputDir.set(generatedParserDir)
        pathToParser.set("io/github/asmflow/assembly/armv7/parser/ARMv7Parser.java")
        pathToPsiRoot.set("io/github/asmflow/assembly/armv7/psi")
        purgeOldFiles.set(true)
    }

    withType<Copy> {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    }

    withType<JavaCompile> {
        dependsOn(generateLexer, generateParser)

        sourceCompatibility = "25"
        targetCompatibility = "25"
    }

    withType<KotlinCompile> {
        dependsOn(generateLexer, generateParser)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_25)
    }

    sourceSets {
        main {
            kotlin.srcDir("src/main/kotlin")
        }

        test {
            kotlin.srcDir("src/test/kotlin")
            resources.srcDir("src/test/resources")
        }
    }
}

sourceSets {
    main {
        java.srcDir(generatedLexerDir)
        java.srcDir(generatedParserDir)
        resources.srcDirs("src/main/resources")
    }
}

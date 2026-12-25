import org.gradle.jvm.toolchain.JavaToolchainService

plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

group = "postworlddiary.c0ral"
version = "2026.3.3_1b"
description = "c0ral 2026.3.3_1b: TPS, tab list, nicknames, profiles, private messages, mail, roles, visitors, moderation, locker, veinminer, Discord, AFK, and backups for Paper."

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.277-stable")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

val java25Launcher = project.extensions.getByType(JavaToolchainService::class.java).launcherFor {
    languageVersion.set(JavaLanguageVersion.of(25))
}

val prepareRunDirectory = tasks.register("prepareRunDirectory") {
    outputs.upToDateWhen { false }

    doLast {
        val runDirectory = layout.projectDirectory.dir("run").asFile
        runDirectory.mkdirs()

        val eula = runDirectory.resolve("eula.txt")
        if (!eula.exists()) {
            eula.writeText("eula=true\n")
        }

        val serverProperties = runDirectory.resolve("server.properties")
        if (!serverProperties.exists()) {
            serverProperties.writeText(
                """
                online-mode=false
                white-list=false
                motd=c0ral dev server
                server-port=25565
                max-players=20
                spawn-protection=0
                view-distance=4
                simulation-distance=4
                enable-rcon=true
                rcon.port=25575
                rcon.password=c0ral
                broadcast-rcon-to-ops=false
                level-name=world
                level-seed=coochie
                level-type=minecraft:normal
                gamemode=survival
                difficulty=normal
                """.trimIndent() + "\n"
            )
        }
    }
}

tasks {
    compileJava {
        options.encoding = "UTF-8"
        options.release = 25
    }

    processResources {
        val props = mapOf(
            "version" to version,
            "description" to project.description,
        )
        inputs.properties(props)
        filteringCharset = "UTF-8"
        filesMatching("plugin.yml") {
            expand(props)
        }
    }

    runServer {
        dependsOn(prepareRunDirectory)
        minecraftVersion("26.3")
        javaLauncher.set(java25Launcher)
        jvmArgs("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
    }
}

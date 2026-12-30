plugins {
    id("java")
    idea
    id("xyz.jpenilla.run-paper") version "3.1.0"
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24"
    id("com.gradleup.shadow") version "9.3.1"
}

tasks.shadowJar {
    relocate("com.github.retrooper.packetevents", "thepangel.fauth.libs.packetevents")
    relocate("io.github.retrooper.packetevents", "thepangel.fauth.libs.packetevents")
    relocate("com.google.gson", "thepangel.fauth.libs.gson")

    val minecraftVersion = project.property("minecraft_version")
    val pluginVersion = project.property("version")
    archiveBaseName.set("FAuth-$pluginVersion+$minecraftVersion")
    archiveVersion.set("")
    archiveClassifier.set("")


    minimize()
}

repositories {
    maven(url = "https://repo.papermc.io/repository/maven-public/") {
        name = "papermc"
    }
    maven { url = uri("https://repo.codemc.io/repository/maven-releases/") }
    maven { url = uri("https://repo.codemc.io/repository/maven-snapshots/") }
    maven { url = uri("https://repo.opencollab.dev/main/") }
    mavenCentral()
}

dependencies {
    paperweight.paperDevBundle("26.4.1.build.+")
    implementation(project(":core"))
    implementation("com.github.retrooper:packetevents-spigot:2.15.2-SNAPSHOT")
    implementation("com.google.code.gson:gson:2.11.0")

    compileOnly("org.geysermc.floodgate:api:2.2.5-SNAPSHOT")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}


idea {
    module {
        isDownloadJavadoc = true
    }
}

tasks {
    runServer {
        minecraftVersion("26.4.1")
    }
}


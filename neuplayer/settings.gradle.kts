import java.util.zip.ZipFile
import java.security.MessageDigest
import java.net.URI
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") } // NewPipeExtractor
    }
}
rootProject.name = "NeuPlayer"
include(":app")

// The repository already contains these binary resources. Only these assets are shared.
// The regular standalone source distribution includes them directly.
val originalSha = "486caebd435e6a02ef0b938479b72f709bac269a43573bca4c54ded4541f8940"
fun hasOriginalBytes(candidate: File): Boolean {
    if (!candidate.isFile) return false
    val md = MessageDigest.getInstance("SHA-256")
    candidate.inputStream().buffered().use { stream ->
        val buffer = ByteArray(65536)
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            md.update(buffer, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) } == originalSha
}
val original = listOf(file("../../neuplayer.zip"), file("../neuplayer.zip"), file(".gradle/neuplayer-original.zip"))
    .firstOrNull { hasOriginalBytes(it) } ?: file(".gradle/neuplayer-original.zip").also { archive ->
        archive.parentFile.mkdirs()
        val source = URI("https://raw.githubusercontent.com/namelessamnesia/apphub/a10dfdfc8a5f537e507621bb60ec12b6d08fdd6c/neuplayer.zip")
        source.toURL().openStream().use { input ->
            archive.outputStream().use { output -> input.copyTo(output) }
        }
        check(hasOriginalBytes(archive)) { "NeuPlayer base ZIP checksum mismatch" }
    }
ZipFile(original).use { zip ->
    zip.entries().asSequence().filterNot { it.isDirectory }.forEach { entry ->
        val path = entry.name.removePrefix("neuplayer/")
        if ((path.startsWith("app/src/main/res/") || path.startsWith("app/src/main/assets/") ||
            path == "app/debug.keystore") && path != "app/src/main/assets/track_filters.json") {
            val target = File(rootDir, path).canonicalFile
            check(target.toPath().startsWith(rootDir.canonicalFile.toPath()))
            if (!target.exists()) {
                target.parentFile.mkdirs()
                zip.getInputStream(entry).use { input -> target.outputStream().use { output -> input.copyTo(output) } }
            }
        }
    }
}

// In a source checkout the recording database remains in the pre-existing catalog ZIP.
val catalog = file("app/src/main/assets/track_filters.json")
if (!catalog.isFile) {
    val base = listOf(file("../neuplayer-filters.zip"), file("../../neuplayer-filters.zip")).first { it.isFile }
    ZipFile(base).use { z ->
        catalog.parentFile.mkdirs()
        z.getInputStream(z.getEntry("neuplayer/app/src/main/assets/track_filters.json")).use { src ->
            catalog.outputStream().use { dst -> src.copyTo(dst) }
        }
    }
}

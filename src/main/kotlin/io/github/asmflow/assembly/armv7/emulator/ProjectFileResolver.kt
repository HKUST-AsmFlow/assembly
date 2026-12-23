package io.github.asmflow.assembly.armv7.emulator

import com.intellij.openapi.project.Project
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Resolves guest-supplied paths to files inside the project directory only.
 */
class ProjectFileResolver(private val project: Project) {
    /**
     * Returns the real path of [path], or throws an [IOException] whose message can be shown to
     * the user.
     */
    fun resolve(path: String): Path {
        val base = project.basePath?.let { Paths.get(it).toAbsolutePath().normalize() }
            ?: throw IOException("project has no base directory")

        val candidate = base.resolve(path).normalize()
        if (!candidate.startsWith(base)) throw IOException("path is outside the project: $path")
        if (!Files.isRegularFile(candidate)) throw IOException("file does not exist: $path")

        // A symlink inside the project can still point outside it
        val realFile = candidate.toRealPath()
        if (!realFile.startsWith(base.toRealPath())) throw IOException("path is outside the project: $path")
        return realFile
    }
}

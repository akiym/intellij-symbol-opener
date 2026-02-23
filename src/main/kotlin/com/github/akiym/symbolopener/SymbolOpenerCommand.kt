package com.github.akiym.symbolopener

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.JBProtocolCommand
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.wm.WindowManager
import java.nio.file.Path
import kotlin.io.path.exists

class SymbolOpenerCommand : JBProtocolCommand("com.github.akiym.symbol-opener") {
    override suspend fun execute(target: String?, parameters: Map<String, String>, fragment: String?): String? {
        val symbol = parameters["symbol"]
        val file = parameters["file"]
        val cwd = parameters["cwd"] ?: return "Missing 'cwd' parameter"

        if (symbol == null && file == null) {
            return "Missing 'symbol' or 'file' parameter"
        }

        val cwdPath = Path.of(cwd).normalize()
        if (!cwdPath.exists()) {
            return "Directory does not exist: $cwd"
        }

        val project = findProjectByCwd(cwdPath) ?: openProject(cwd) ?: return "Failed to open project at $cwd"

        ApplicationManager.getApplication().invokeLater {
            WindowManager.getInstance().getFrame(project)?.toFront()
        }

        DumbService.getInstance(project).runWhenSmart {
            ApplicationManager.getApplication().invokeLater {
                if (!project.isDisposed) {
                    if (file != null) {
                        val line = parameters["line"]?.toIntOrNull()?.takeIf { it > 0 }
                        val endLine = parameters["endLine"]?.toIntOrNull()?.takeIf { it > 0 }
                        val column = parameters["column"]?.toIntOrNull()?.takeIf { it > 0 }
                        FileResolver.resolveAndOpen(project, file, cwd, line, endLine, column)
                    } else if (symbol != null) {
                        val kind = parameters["kind"]
                        SymbolResolver.resolveAndNavigate(project, symbol, kind)
                    }
                }
            }
        }

        return null
    }

    private fun findProjectByCwd(cwdPath: Path): Project? {
        return ProjectManager.getInstance().openProjects.find { project ->
            project.basePath?.let {
                try {
                    Path.of(it).normalize().toRealPath() == cwdPath.toRealPath()
                } catch (_: Exception) {
                    false
                }
            } ?: false
        }
    }

    private fun openProject(path: String): Project? {
        return ProjectManager.getInstance().loadAndOpenProject(path)
    }
}

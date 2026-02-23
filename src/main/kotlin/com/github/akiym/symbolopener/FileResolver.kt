package com.github.akiym.symbolopener

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.search.FilenameIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.ui.ColoredListCellRenderer
import com.intellij.openapi.ui.popup.JBPopupFactory
import java.nio.file.Path
import javax.swing.JList

object FileResolver {
    private val LOG = Logger.getInstance(FileResolver::class.java)

    fun resolveAndOpen(project: Project, filePath: String, cwd: String, line: Int?, endLine: Int?, column: Int?) {
        try {
            val cwdPath = Path.of(cwd).normalize()

            // 1. Absolute path
            if (Path.of(filePath).isAbsolute) {
                val vf = LocalFileSystem.getInstance().findFileByPath(filePath)
                if (vf != null && !vf.isDirectory) {
                    openFile(project, vf, line, endLine, column)
                    return
                }
            }

            // 2. Relative path from cwd
            val resolvedPath = cwdPath.resolve(filePath).normalize()
            val vf = LocalFileSystem.getInstance().findFileByPath(resolvedPath.toString())
            if (vf != null && !vf.isDirectory) {
                openFile(project, vf, line, endLine, column)
                return
            }

            // 3. Partial path - search for files whose path ends with the given path
            val fileName = Path.of(filePath).fileName.toString()
            val scope = GlobalSearchScope.projectScope(project)
            val suffix = if (filePath.startsWith("/")) filePath else "/$filePath"
            val candidates = FilenameIndex.getVirtualFilesByName(fileName, scope)
                .filter { it.path.endsWith(suffix) }

            when {
                candidates.size == 1 -> openFile(project, candidates.first(), line, endLine, column)
                candidates.size > 1 -> showFileChooser(project, candidates, filePath, line, endLine, column)
                else -> {
                    NotificationGroupManager.getInstance()
                        .getNotificationGroup("Symbol Opener")
                        .createNotification("File not found: $filePath", NotificationType.WARNING)
                        .notify(project)
                }
            }
        } catch (e: Exception) {
            LOG.warn("Failed to open file: $filePath", e)
            NotificationGroupManager.getInstance()
                .getNotificationGroup("Symbol Opener")
                .createNotification("Error opening file: $filePath", NotificationType.ERROR)
                .notify(project)
        }
    }

    private fun openFile(project: Project, file: VirtualFile, line: Int?, endLine: Int?, column: Int?) {
        if (line != null) {
            val descriptor = OpenFileDescriptor(project, file, line - 1, (column ?: 1) - 1)
            descriptor.navigate(true)
            if (endLine != null) {
                val editor = FileEditorManager.getInstance(project).selectedTextEditor
                if (editor != null) {
                    val document = editor.document
                    val startOffset = document.getLineStartOffset(line - 1)
                    val endOffset = document.getLineEndOffset((endLine - 1).coerceAtMost(document.lineCount - 1))
                    editor.selectionModel.setSelection(startOffset, endOffset)
                }
            }
        } else {
            FileEditorManager.getInstance(project).openFile(file, true)
        }
    }

    private fun showFileChooser(project: Project, files: Collection<VirtualFile>, filePath: String, line: Int?, endLine: Int?, column: Int?) {
        val fileList = files.toList()
        val basePath = project.basePath ?: ""
        JBPopupFactory.getInstance()
            .createPopupChooserBuilder(fileList)
            .setTitle("Multiple files found: $filePath")
            .setRenderer(object : ColoredListCellRenderer<VirtualFile>() {
                override fun customizeCellRenderer(
                    list: JList<out VirtualFile>,
                    value: VirtualFile,
                    index: Int,
                    selected: Boolean,
                    hasFocus: Boolean,
                ) {
                    icon = value.fileType.icon
                    val relativePath = if (basePath.isNotEmpty() && value.path.startsWith(basePath)) {
                        value.path.removePrefix(basePath).removePrefix("/")
                    } else {
                        value.path
                    }
                    append(relativePath)
                }
            })
            .setItemChosenCallback { openFile(project, it, line, endLine, column) }
            .setNamerForFiltering { it.name }
            .createPopup()
            .showInFocusCenter()
    }
}

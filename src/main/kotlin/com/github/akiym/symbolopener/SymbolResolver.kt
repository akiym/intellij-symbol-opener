package com.github.akiym.symbolopener

import com.intellij.find.FindManager
import com.intellij.find.findInProject.FindInProjectManager
import com.intellij.ide.util.gotoByName.GotoClassModel2
import com.intellij.ide.util.gotoByName.GotoSymbolModel2
import com.intellij.navigation.NavigationItem
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiNamedElement
import com.intellij.ui.ColoredListCellRenderer
import com.intellij.ui.SimpleTextAttributes
import javax.swing.JList

object SymbolResolver {
    private val LOG = Logger.getInstance(SymbolResolver::class.java)

    fun resolveAndNavigate(project: Project, symbolName: String, kind: String?) {
        val disposable = Disposer.newDisposable("SymbolResolver")
        try {
            val symbolModel = GotoSymbolModel2(project, disposable)
            val classModel = GotoClassModel2(project)

            val navigationItems = findNavigationItems(symbolModel, classModel, symbolName)

            val filtered = if (kind != null) {
                val kindFiltered = navigationItems.filter { matchesKind(it, kind) }
                kindFiltered.ifEmpty { navigationItems }
            } else {
                navigationItems
            }

            when {
                filtered.size == 1 -> filtered[0].navigate(true)
                filtered.size > 1 -> showSymbolChooser(filtered, symbolName)
                else -> searchInFiles(project, symbolName)
            }
        } catch (e: Exception) {
            LOG.warn("Failed to resolve symbol: $symbolName", e)
            NotificationGroupManager.getInstance()
                .getNotificationGroup("Symbol Opener")
                .createNotification("Error searching for symbol: $symbolName", NotificationType.ERROR)
                .notify(project)
        } finally {
            Disposer.dispose(disposable)
        }
    }

    private fun findNavigationItems(
        symbolModel: GotoSymbolModel2,
        classModel: GotoClassModel2,
        symbolName: String,
    ): List<NavigationItem> {
        val symbolElements = symbolModel.getElementsByName(symbolName, false, symbolName)
        val classElements = classModel.getElementsByName(symbolName, false, symbolName)

        if (symbolElements.isNotEmpty() || classElements.isNotEmpty()) {
            return (symbolElements.toList() + classElements.toList())
                .distinct()
                .filterIsInstance<NavigationItem>()
        }

        // Some languages (e.g. Go) index symbols with package-qualified names
        // (e.g. "main.funcName"). If exact match fails, search for names ending
        // with ".<symbolName>" and look up those qualified names.
        val suffix = ".$symbolName"
        val qualifiedNames = symbolModel.getNames(false)
            .filter { it.endsWith(suffix) }
        val qualifiedClassNames = classModel.getNames(false)
            .filter { it.endsWith(suffix) }

        val items = mutableListOf<Any>()
        for (name in qualifiedNames) {
            items.addAll(symbolModel.getElementsByName(name, false, name))
        }
        for (name in qualifiedClassNames) {
            items.addAll(classModel.getElementsByName(name, false, name))
        }

        return items.distinct().filterIsInstance<NavigationItem>()
    }

    private fun showSymbolChooser(items: List<NavigationItem>, symbolName: String) {
        JBPopupFactory.getInstance()
            .createPopupChooserBuilder(items)
            .setTitle("Multiple symbols found: $symbolName")
            .setRenderer(object : ColoredListCellRenderer<NavigationItem>() {
                override fun customizeCellRenderer(
                    list: JList<out NavigationItem>,
                    value: NavigationItem,
                    index: Int,
                    selected: Boolean,
                    hasFocus: Boolean,
                ) {
                    val presentation = value.presentation
                    icon = presentation?.getIcon(false)
                    append(value.name ?: "unknown")
                    presentation?.locationString?.let {
                        append("  $it", SimpleTextAttributes.GRAYED_ATTRIBUTES)
                    }
                }
            })
            .setItemChosenCallback { it.navigate(true) }
            .setNamerForFiltering { it.name ?: "" }
            .createPopup()
            .showInFocusCenter()
    }

    private fun searchInFiles(project: Project, symbolName: String) {
        val findModel = FindManager.getInstance(project).findInProjectModel.clone()
        findModel.stringToFind = symbolName
        FindInProjectManager.getInstance(project).findInPath(findModel)
    }

    private fun matchesKind(item: NavigationItem, kind: String): Boolean {
        if (item !is PsiElement) return true
        val psiKind = when (item) {
            is PsiNamedElement -> item.node?.elementType?.toString()?.lowercase()
            else -> null
        } ?: item.javaClass.simpleName.lowercase()
        return when (kind.lowercase()) {
            "class" -> psiKind.endsWith("class") || psiKind == "class_definition"
            "function" -> "function" in psiKind || "method" in psiKind || psiKind == "fun"
            "method" -> "method" in psiKind || psiKind == "fun"
            "interface" -> "interface" in psiKind
            "struct" -> "struct" in psiKind
            "enum" -> "enum" in psiKind && "member" !in psiKind
            "field", "property" -> "field" in psiKind || "property" in psiKind
            "variable" -> "variable" in psiKind || "val" == psiKind || "var" == psiKind
            "constant" -> "const" in psiKind
            else -> true
        }
    }
}

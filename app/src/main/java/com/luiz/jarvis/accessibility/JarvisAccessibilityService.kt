package com.luiz.jarvis.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.luiz.jarvis.core.TextNorm

data class ScreenElement(val text: String, val clickable: Boolean, val editable: Boolean)

/**
 * Controle de tela real via Accessibility Service.
 * Só funciona depois que o Luiz ativa em Configurações > Acessibilidade.
 * Lê apenas o que está visível na tela (ex.: no WhatsApp, só a conversa aberta).
 * Nunca contorna senha/biometria/bloqueio de outro app.
 */
class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Guardamos só o pacote da janela atual, pra mostrar no painel.
        event?.packageName?.let { currentPackage = it.toString() }
    }

    override fun onInterrupt() {}

    /** Textos e botões visíveis na tela atual. */
    fun readScreen(maxElements: Int = 60): List<ScreenElement> {
        val root = rootInActiveWindow ?: return emptyList()
        val out = mutableListOf<ScreenElement>()
        collect(root, out, maxElements)
        return out
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<ScreenElement>, max: Int) {
        if (out.size >= max) return
        val text = (node.text?.toString() ?: node.contentDescription?.toString() ?: "").trim()
        if (text.isNotEmpty() && node.isVisibleToUser) {
            out.add(ScreenElement(text, node.isClickable, node.isEditable))
        }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collect(it, out, max) }
        }
    }

    /** Clica no primeiro elemento cujo texto casa com [target]. */
    fun clickByText(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val wanted = TextNorm.normalize(target)
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, candidates)
        val match = candidates
            .filter { node ->
                val t = TextNorm.normalize(
                    node.text?.toString() ?: node.contentDescription?.toString() ?: ""
                )
                t.isNotEmpty() && (t == wanted || t.contains(wanted) || wanted.contains(t))
            }
            .minByOrNull {
                TextNorm.normalize(it.text?.toString() ?: it.contentDescription?.toString() ?: "").length
            } ?: return false
        return clickNodeOrParent(match)
    }

    private fun collectNodes(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        out.add(node)
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collectNodes(it, out) }
        }
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo?): Boolean {
        var current = node
        var hops = 0
        while (current != null && hops < 6) {
            if (current.isClickable && current.isEnabled) {
                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            }
            current = current.parent
            hops++
        }
        return false
    }

    /** Rola a tela: tenta nó rolável, senão gesto de deslize. */
    fun scroll(down: Boolean): Boolean {
        val root = rootInActiveWindow
        if (root != null) {
            val nodes = mutableListOf<AccessibilityNodeInfo>()
            collectNodes(root, nodes)
            val scrollable = nodes.firstOrNull { it.isScrollable }
            if (scrollable != null) {
                val action = if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                if (scrollable.performAction(action)) return true
            }
        }
        return swipe(down)
    }

    private fun swipe(down: Boolean): Boolean {
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels / 2f
        val startY = if (down) metrics.heightPixels * 0.75f else metrics.heightPixels * 0.30f
        val endY = if (down) metrics.heightPixels * 0.30f else metrics.heightPixels * 0.75f
        val path = Path().apply { moveTo(x, startY); lineTo(x, endY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 350))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    /** Digita no campo de texto focado (ou no primeiro campo editável). */
    fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val target = focused ?: run {
            val nodes = mutableListOf<AccessibilityNodeInfo>()
            collectNodes(root, nodes)
            nodes.firstOrNull { it.isEditable }
        } ?: return false
        if (!target.isFocused) target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun globalAction(kind: String): Boolean {
        val action = when (kind) {
            "voltar" -> GLOBAL_ACTION_BACK
            "inicio" -> GLOBAL_ACTION_HOME
            "recentes" -> GLOBAL_ACTION_RECENTS
            else -> return false
        }
        return performGlobalAction(action)
    }

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
            private set

        @Volatile
        var currentPackage: String = ""
            private set

        val isActive: Boolean get() = instance != null
    }
}

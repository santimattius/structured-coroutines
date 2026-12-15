package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.FUN
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtProperty

internal class RememberedScopeInitRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:remembered-scope-init"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != FUN) return
        val function = node.psi as? KtNamedFunction ?: return
        val body = function.explicitComposableBody() ?: return
        for ((index, statement) in body.statements.withIndex()) {
            val qualified = statement as? KtDotQualifiedExpression ?: continue
            val launch = qualified.selectorExpression as? KtCallExpression ?: continue
            if (!launch.matchesImportedSelector(LAUNCH)) continue
            val receiver = qualified.receiverExpression
            val scopeFactory = if (receiver is KtNameReferenceExpression) {
                val property = body.statements.getOrNull(index - 1) as? KtProperty ?: continue
                if (property.isVar || property.hasDelegate() || property.name != receiver.getReferencedName()) continue
                property.initializer?.directCall()
            } else {
                receiver.directCall()
            }
            if (scopeFactory?.matchesWrittenCallee(REMEMBER_SCOPE) == true) {
                emit(qualified.node.startOffset, "[COMPOSE_002] Start initialization in LaunchedEffect instead of launching a remembered scope during composition.")
            }
        }
    }

    private companion object {
        val LAUNCH = setOf("kotlinx.coroutines.launch")
        val REMEMBER_SCOPE = setOf("androidx.compose.runtime.rememberCoroutineScope")
    }
}
